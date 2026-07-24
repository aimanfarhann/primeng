package com.sakai.backend.checkout;

import com.sakai.backend.cart.Cart;
import com.sakai.backend.cart.CartItem;
import com.sakai.backend.cart.CartItemRepository;
import com.sakai.backend.cart.CartRepository;
import com.sakai.backend.cart.CartStatus;
import com.sakai.backend.catalog.Product;
import com.sakai.backend.catalog.ProductRepository;
import com.sakai.backend.catalog.ProductVariant;
import com.sakai.backend.catalog.ProductVariantRepository;
import com.sakai.backend.checkout.CheckoutCalculator.Line;
import com.sakai.backend.checkout.CheckoutCalculator.Totals;
import com.sakai.backend.checkout.dto.CheckoutDtos.AddressInput;
import com.sakai.backend.checkout.dto.CheckoutDtos.CheckoutSummary;
import com.sakai.backend.checkout.dto.CheckoutDtos.OrderItemResponse;
import com.sakai.backend.checkout.dto.CheckoutDtos.OrderResponse;
import com.sakai.backend.checkout.dto.CheckoutDtos.PlaceOrderRequest;
import com.sakai.backend.checkout.dto.CheckoutDtos.ShippingOptionResponse;
import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.inventory.InventoryService;
import com.sakai.backend.inventory.StockReservation;
import com.sakai.backend.order.AddressSnapshot;
import com.sakai.backend.order.Order;
import com.sakai.backend.order.OrderItem;
import com.sakai.backend.order.OrderItemRepository;
import com.sakai.backend.order.OrderNumberGenerator;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.order.OrderStateMachine;
import com.sakai.backend.order.OrderStatus;
import com.sakai.backend.order.OrderStatusHistory;
import com.sakai.backend.order.OrderStatusHistoryRepository;
import com.sakai.backend.payment.PaymentProvider.PaymentIntent;
import com.sakai.backend.payment.PaymentService;
import com.sakai.backend.promotion.Coupon;
import com.sakai.backend.promotion.CouponService;
import com.sakai.backend.shipping.Region;
import com.sakai.backend.shipping.ShippingRate;
import com.sakai.backend.shipping.ShippingService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The checkout flow: preview totals/shipping, then place an order (snapshot
 * prices per 5.1, reserve stock per 5.2, redeem coupon per 5.7, compute totals
 * per 5.8, create a payment intent).
 */
@Service
public class CheckoutService {

    private static final String ORDER_REF = "ORDER";

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final CheckoutCalculator calculator;
    private final CouponService couponService;
    private final ShippingService shippingService;
    private final InventoryService inventoryService;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final OrderNumberGenerator orderNumberGenerator;
    private final OrderStateMachine stateMachine;
    private final PaymentService paymentService;
    private final BigDecimal taxRate;
    private final long reservationTtlMs;

    public CheckoutService(CartRepository cartRepository, CartItemRepository cartItemRepository,
                           ProductVariantRepository variantRepository, ProductRepository productRepository,
                           CheckoutCalculator calculator, CouponService couponService, ShippingService shippingService,
                           InventoryService inventoryService, OrderRepository orderRepository,
                           OrderItemRepository orderItemRepository, OrderStatusHistoryRepository historyRepository,
                           OrderNumberGenerator orderNumberGenerator, OrderStateMachine stateMachine,
                           PaymentService paymentService,
                           @Value("${app.tax.rate}") BigDecimal taxRate,
                           @Value("${app.inventory.reservation-ttl-ms}") long reservationTtlMs) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.calculator = calculator;
        this.couponService = couponService;
        this.shippingService = shippingService;
        this.inventoryService = inventoryService;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.orderNumberGenerator = orderNumberGenerator;
        this.stateMachine = stateMachine;
        this.paymentService = paymentService;
        this.taxRate = taxRate;
        this.reservationTtlMs = reservationTtlMs;
    }

    private record LineData(ProductVariant variant, String productName, int quantity) {
    }

    @Transactional(readOnly = true)
    public List<ShippingOptionResponse> shippingOptions(Cart cart, Region region) {
        int weight = calculator.totalWeight(buildLines(loadLineData(cart)));
        return shippingService.optionsFor(region, weight).stream()
                .map(r -> new ShippingOptionResponse(r.getId(), r.getName(), r.getPrice(), r.getEstimatedDays()))
                .toList();
    }

    @Transactional(readOnly = true)
    public CheckoutSummary preview(Cart cart, Region region, String couponCode, UUID shippingRateId, UUID userId) {
        List<LineData> lineData = loadLineData(cart);
        if (lineData.isEmpty()) {
            throw new BadRequestException("Your cart is empty");
        }
        List<Line> lines = buildLines(lineData);
        BigDecimal subtotal = calculator.subtotal(lines);
        int weight = calculator.totalWeight(lines);

        BigDecimal discount = BigDecimal.ZERO;
        String appliedCoupon = null;
        if (couponCode != null && !couponCode.isBlank()) {
            Coupon coupon = couponService.validate(couponCode, subtotal, userId);
            discount = couponService.computeDiscount(coupon, subtotal);
            appliedCoupon = coupon.getCode();
        }

        List<ShippingRate> options = shippingService.optionsFor(region, weight);
        ShippingRate rate = shippingRateId != null
                ? shippingService.require(shippingRateId)
                : options.stream().min((a, b) -> a.getPrice().compareTo(b.getPrice()))
                        .orElseThrow(() -> new BadRequestException("No shipping option for this region and weight"));

        Totals totals = calculator.calculate(lines, discount, rate.getPrice(), taxRate);
        List<ShippingOptionResponse> optionResponses = options.stream()
                .map(r -> new ShippingOptionResponse(r.getId(), r.getName(), r.getPrice(), r.getEstimatedDays()))
                .toList();

        return new CheckoutSummary(totals.subtotal(), totals.discountTotal(), totals.shippingTotal(),
                totals.taxTotal(), totals.grandTotal(), appliedCoupon, weight, optionResponses);
    }

    @Transactional
    public OrderResponse placeOrder(Cart cart, PlaceOrderRequest request, UUID userId, String userEmail) {
        List<LineData> lineData = loadLineData(cart);
        if (lineData.isEmpty()) {
            throw new BadRequestException("Your cart is empty");
        }
        Region region = parseRegion(request.region());
        String email = userEmail != null ? userEmail : request.customerEmail();
        if (email == null || email.isBlank()) {
            throw new BadRequestException("A customer email is required");
        }

        List<Line> lines = buildLines(lineData);
        BigDecimal subtotal = calculator.subtotal(lines);
        int weight = calculator.totalWeight(lines);

        Coupon coupon = null;
        BigDecimal discount = BigDecimal.ZERO;
        if (request.couponCode() != null && !request.couponCode().isBlank()) {
            coupon = couponService.validate(request.couponCode(), subtotal, userId);
            discount = couponService.computeDiscount(coupon, subtotal);
        }

        ShippingRate rate = request.shippingRateId() != null
                ? shippingService.require(request.shippingRateId())
                : shippingService.cheapestFor(region, weight);
        Totals totals = calculator.calculate(lines, discount, rate.getPrice(), taxRate);

        // Create the order and its initial history.
        Order order = new Order(orderNumberGenerator.next(), userId, email.toLowerCase(), OrderStatus.CREATED);
        order.setSubtotal(totals.subtotal());
        order.setDiscountTotal(totals.discountTotal());
        order.setShippingTotal(totals.shippingTotal());
        order.setTaxTotal(totals.taxTotal());
        order.setGrandTotal(totals.grandTotal());
        order.setShippingAddress(toSnapshot(request.shippingAddress()));
        order.setBillingAddress(toSnapshot(request.billingAddress() != null ? request.billingAddress() : request.shippingAddress()));
        if (coupon != null) {
            order.setCouponCode(coupon.getCode());
        }
        order.setNotes(request.notes());
        orderRepository.saveAndFlush(order);
        historyRepository.save(new OrderStatusHistory(order.getId(), null, OrderStatus.CREATED, "system", "Order created"));

        // Reserve stock for every line. Roll back our reservations if any line fails.
        Instant expiry = Instant.now().plusMillis(reservationTtlMs);
        List<UUID> reservationIds = new ArrayList<>();
        try {
            for (LineData line : lineData) {
                StockReservation reservation = inventoryService.reserve(
                        line.variant().getId(), line.quantity(), ORDER_REF, order.getId(), expiry);
                reservationIds.add(reservation.getId());
            }
        } catch (RuntimeException stockError) {
            reservationIds.forEach(inventoryService::releaseReservation);
            throw stockError;
        }

        // Snapshot each line onto the order (5.1).
        for (LineData line : lineData) {
            orderItemRepository.save(new OrderItem(order.getId(), line.variant().getId(), line.variant().getSku(),
                    line.productName(), line.variant().getAttributes(), line.variant().getPrice(), line.quantity()));
        }

        if (coupon != null) {
            couponService.redeem(coupon, order.getId(), userId, totals.discountTotal());
        }

        stateMachine.transition(order, OrderStatus.AWAITING_PAYMENT, "system", "Awaiting payment");
        order.setPlacedAt(Instant.now());
        orderRepository.save(order);

        PaymentIntent intent = paymentService.createIntentForOrder(order, totals.grandTotal(), null);

        cart.setStatus(CartStatus.CONVERTED);
        cartRepository.save(cart);

        return toOrderResponse(order, intent.redirectUrl());
    }

    @Transactional(readOnly = true)
    public OrderResponse toOrderResponse(Order order, String paymentRedirectUrl) {
        List<OrderItemResponse> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .map(i -> new OrderItemResponse(i.getId(), i.getVariantId(), i.getSkuSnapshot(),
                        i.getProductNameSnapshot(), i.getVariantAttributesSnapshot(), i.getUnitPrice(),
                        i.getQuantity(), i.getLineTotal()))
                .toList();
        return new OrderResponse(order.getOrderNumber(), order.getStatus().name(), order.getCustomerEmail(),
                order.getSubtotal(), order.getDiscountTotal(), order.getShippingTotal(), order.getTaxTotal(),
                order.getGrandTotal(), order.getCurrency(), order.getCouponCode(), order.getPlacedAt(),
                order.getCarrier(), order.getTrackingNumber(), items, paymentRedirectUrl);
    }

    private List<LineData> loadLineData(Cart cart) {
        List<LineData> result = new ArrayList<>();
        for (CartItem item : cartItemRepository.findByCartIdOrderByAddedAtAsc(cart.getId())) {
            ProductVariant variant = variantRepository.findById(item.getVariantId())
                    .orElseThrow(() -> new NotFoundException("Variant not found: " + item.getVariantId()));
            Product product = productRepository.findById(variant.getProductId()).orElse(null);
            result.add(new LineData(variant, product != null ? product.getName() : "Product", item.getQuantity()));
        }
        return result;
    }

    private List<Line> buildLines(List<LineData> lineData) {
        return lineData.stream()
                .map(l -> new Line(l.variant().getPrice(), l.quantity(), l.variant().getWeightGrams()))
                .toList();
    }

    private AddressSnapshot toSnapshot(AddressInput input) {
        return new AddressSnapshot(input.recipientName(), input.phone(), input.line1(), input.line2(),
                input.city(), input.state(), input.postcode(), input.country());
    }

    private Region parseRegion(String region) {
        try {
            return Region.valueOf(region.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unknown shipping region: " + region);
        }
    }
}
