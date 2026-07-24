package com.sakai.backend.checkout;

import com.sakai.backend.auth.CurrentUserProvider;
import com.sakai.backend.checkout.dto.CheckoutDtos.OrderResponse;
import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.order.Order;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.payment.Payment;
import com.sakai.backend.payment.PaymentRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer order history and public order/payment status.
 */
@RestController
public class OrderQueryController {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final CheckoutService checkoutService;
    private final CurrentUserProvider currentUserProvider;

    public OrderQueryController(OrderRepository orderRepository, PaymentRepository paymentRepository,
                                CheckoutService checkoutService, CurrentUserProvider currentUserProvider) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.checkoutService = checkoutService;
        this.currentUserProvider = currentUserProvider;
    }

    public record OrderStatusResponse(String orderNumber, String orderStatus, String paymentStatus) {
    }

    @GetMapping("/api/me/orders")
    public Page<OrderResponse> myOrders(Pageable pageable) {
        UUID userId = currentUserProvider.require().getId();
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(order -> checkoutService.toOrderResponse(order, null));
    }

    @GetMapping("/api/me/orders/{orderNumber}")
    public OrderResponse myOrder(@PathVariable String orderNumber) {
        UUID userId = currentUserProvider.require().getId();
        // Ownership check in the service layer: another user's order looks like it
        // does not exist (404, not 403), so order existence is not leaked (spec 5.9).
        Order order = orderRepository.findByOrderNumberAndUserId(orderNumber, userId)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        return checkoutService.toOrderResponse(order, null);
    }

    /** Public: the order-confirmation page reads status here (guest-friendly). */
    @GetMapping("/api/payments/{orderNumber}/status")
    public OrderStatusResponse paymentStatus(@PathVariable String orderNumber) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        String paymentStatus = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(order.getId())
                .map(Payment::getStatus)
                .map(Enum::name)
                .orElse("NONE");
        return new OrderStatusResponse(order.getOrderNumber(), order.getStatus().name(), paymentStatus);
    }
}
