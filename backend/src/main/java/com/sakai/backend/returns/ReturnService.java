package com.sakai.backend.returns;

import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.common.exception.ConflictException;
import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.inventory.InventoryService;
import com.sakai.backend.notification.NotificationService;
import com.sakai.backend.order.Order;
import com.sakai.backend.order.OrderItem;
import com.sakai.backend.order.OrderItemRepository;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.order.OrderStatus;
import com.sakai.backend.order.OrderStatusHistory;
import com.sakai.backend.order.OrderStatusHistoryRepository;
import com.sakai.backend.payment.Payment;
import com.sakai.backend.payment.PaymentProvider;
import com.sakai.backend.payment.PaymentProvider.RefundResult;
import com.sakai.backend.payment.PaymentRepository;
import com.sakai.backend.returns.dto.ReturnDtos.AdminReturnSummary;
import com.sakai.backend.returns.dto.ReturnDtos.CreateReturnRequest;
import com.sakai.backend.returns.dto.ReturnDtos.ReturnItemLine;
import com.sakai.backend.returns.dto.ReturnDtos.ReturnLineInput;
import com.sakai.backend.returns.dto.ReturnDtos.ReturnResponse;
import com.sakai.backend.returns.dto.ReturnDtos.StatusEntry;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer-initiated returns (RMA). Eligibility, a disciplined state machine,
 * proportional refunds (through the Phase 8 restock seam, per returned line), and
 * outbox emails at request/approve/refund.
 */
@Service
public class ReturnService {

    private static final String ORDER_REF = "ORDER";

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository orderHistoryRepository;
    private final ReturnRequestRepository requestRepository;
    private final ReturnRequestItemRepository itemRepository;
    private final ReturnStatusHistoryRepository historyRepository;
    private final ReturnStateMachine stateMachine;
    private final PaymentRepository paymentRepository;
    private final PaymentProvider paymentProvider;
    private final InventoryService inventoryService;
    private final NotificationService notificationService;
    private final int windowDays;
    private final String storeName;
    private final String frontendBaseUrl;

    public ReturnService(OrderRepository orderRepository, OrderItemRepository orderItemRepository,
                         OrderStatusHistoryRepository orderHistoryRepository, ReturnRequestRepository requestRepository,
                         ReturnRequestItemRepository itemRepository, ReturnStatusHistoryRepository historyRepository,
                         ReturnStateMachine stateMachine, PaymentRepository paymentRepository,
                         PaymentProvider paymentProvider, InventoryService inventoryService,
                         NotificationService notificationService,
                         @Value("${app.returns.window-days:14}") int windowDays,
                         @Value("${app.notifications.store-name:Sakai Store}") String storeName,
                         @Value("${app.frontend.base-url:http://localhost:4200}") String frontendBaseUrl) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.orderHistoryRepository = orderHistoryRepository;
        this.requestRepository = requestRepository;
        this.itemRepository = itemRepository;
        this.historyRepository = historyRepository;
        this.stateMachine = stateMachine;
        this.paymentRepository = paymentRepository;
        this.paymentProvider = paymentProvider;
        this.inventoryService = inventoryService;
        this.notificationService = notificationService;
        this.windowDays = windowDays;
        this.storeName = storeName;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    // ---- Customer ----

    @Transactional
    public ReturnResponse requestReturn(UUID userId, String orderNumber, CreateReturnRequest request) {
        Order order = orderRepository.findByOrderNumberAndUserId(orderNumber, userId)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        assertEligible(order);

        List<OrderItem> orderItems = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        Map<UUID, OrderItem> byId = new LinkedHashMap<>();
        orderItems.forEach(i -> byId.put(i.getId(), i));

        for (ReturnLineInput line : request.items()) {
            OrderItem item = byId.get(line.orderItemId());
            if (item == null) {
                throw new BadRequestException("Order item does not belong to this order");
            }
            if (line.quantity() > item.getQuantity()) {
                throw new BadRequestException("Cannot return more than was ordered");
            }
            if (alreadyInActiveReturn(item.getId())) {
                throw new ConflictException("This item is already part of an open return");
            }
        }

        ReturnRequest returnRequest = requestRepository.save(
                new ReturnRequest(order.getId(), parseReason(request.reason()), request.customerNote()));
        for (ReturnLineInput line : request.items()) {
            itemRepository.save(new ReturnRequestItem(returnRequest.getId(), line.orderItemId(), line.quantity()));
        }
        historyRepository.save(new ReturnStatusHistory(returnRequest.getId(), null, ReturnStatus.REQUESTED,
                "customer", "Return requested"));
        enqueueEmail("RETURN_REQUESTED", order, "Return request received",
                "We've received your return request for order " + order.getOrderNumber() + ".");
        return toResponse(returnRequest, order);
    }

    @Transactional(readOnly = true)
    public List<ReturnResponse> myReturns(UUID userId) {
        List<ReturnResponse> result = new ArrayList<>();
        orderRepository.findByUserIdOrderByCreatedAtDesc(userId, Pageable.unpaged()).forEach(order ->
                requestRepository.findByOrderIdOrderByCreatedAtDesc(order.getId())
                        .forEach(r -> result.add(toResponse(r, order))));
        return result;
    }

    @Transactional
    public ReturnResponse cancel(UUID userId, UUID returnId) {
        ReturnRequest request = requireOwned(userId, returnId);
        Order order = orderRepository.findById(request.getOrderId()).orElseThrow();
        stateMachine.transition(request, ReturnStatus.CANCELLED, "customer", "Cancelled by customer");
        return toResponse(request, order);
    }

    // ---- Admin ----

    @Transactional(readOnly = true)
    public Page<AdminReturnSummary> list(ReturnStatus status, Pageable pageable) {
        Page<ReturnRequest> page = status == null
                ? requestRepository.findAllByOrderByCreatedAtDesc(pageable)
                : requestRepository.findByStatusOrderByCreatedAtDesc(status, pageable);
        return page.map(r -> {
            Order order = orderRepository.findById(r.getOrderId()).orElse(null);
            return new AdminReturnSummary(r.getId(), order == null ? "?" : order.getOrderNumber(),
                    order == null ? "?" : order.getCustomerEmail(), r.getStatus().name(), r.getReason().name(),
                    r.getRequestedAt());
        });
    }

    @Transactional(readOnly = true)
    public ReturnResponse detail(UUID returnId) {
        ReturnRequest request = require(returnId);
        return toResponse(request, orderRepository.findById(request.getOrderId()).orElseThrow());
    }

    @Transactional
    public ReturnResponse approve(UUID returnId, String note) {
        ReturnRequest request = require(returnId);
        request.setAdminNote(note);
        Order order = orderRepository.findById(request.getOrderId()).orElseThrow();
        stateMachine.transition(request, ReturnStatus.APPROVED, "admin", note);
        enqueueEmail("RETURN_APPROVED", order, "Return approved",
                "Your return for order " + order.getOrderNumber() + " is approved. Please ship the items back.");
        return toResponse(request, order);
    }

    @Transactional
    public ReturnResponse reject(UUID returnId, String note) {
        ReturnRequest request = require(returnId);
        request.setAdminNote(note);
        Order order = orderRepository.findById(request.getOrderId()).orElseThrow();
        stateMachine.transition(request, ReturnStatus.REJECTED, "admin", note);
        return toResponse(request, order);
    }

    @Transactional
    public ReturnResponse markReceived(UUID returnId) {
        ReturnRequest request = require(returnId);
        Order order = orderRepository.findById(request.getOrderId()).orElseThrow();
        stateMachine.transition(request, ReturnStatus.RECEIVED, "admin", "Items received");
        return toResponse(request, order);
    }

    /**
     * Refunds a received return: proportional amount through the payment provider,
     * per-line restock of exactly the returned quantities (Phase 8 seam), then
     * REFUNDED. A double-refund is blocked — only a RECEIVED return can be refunded.
     */
    @Transactional
    public ReturnResponse refund(UUID returnId) {
        ReturnRequest request = require(returnId);
        if (request.getStatus() != ReturnStatus.RECEIVED) {
            throw new ConflictException("Only a received return can be refunded");
        }
        Order order = orderRepository.findById(request.getOrderId()).orElseThrow();
        Payment payment = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(order.getId())
                .orElseThrow(() -> new BadRequestException("No payment to refund"));

        List<ReturnRequestItem> lines = itemRepository.findByReturnRequestId(returnId);
        BigDecimal returnedGoods = BigDecimal.ZERO;
        for (ReturnRequestItem line : lines) {
            OrderItem item = orderItemRepository.findById(line.getOrderItemId()).orElseThrow();
            returnedGoods = returnedGoods.add(item.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity())));
        }
        BigDecimal amount = ReturnRefundCalculator.proportionalRefund(returnedGoods, order.getSubtotal(),
                order.getDiscountTotal(), order.getTaxTotal());

        RefundResult result = paymentProvider.refund(payment, amount);
        if (!result.success()) {
            throw new BadRequestException("Refund failed at the payment gateway");
        }
        // Restock exactly the returned quantities (per line), via the Phase 8 seam.
        for (ReturnRequestItem line : lines) {
            OrderItem item = orderItemRepository.findById(line.getOrderItemId()).orElseThrow();
            inventoryService.restock(item.getVariantId(), line.getQuantity(), ORDER_REF, order.getId(), "rma:" + returnId);
        }
        request.setRefundAmount(amount);
        stateMachine.transition(request, ReturnStatus.REFUNDED, "admin", "Refund " + result.reference());
        enqueueEmail("RETURN_REFUNDED", order, "Refund completed",
                "We've refunded RM " + amount + " for your return on order " + order.getOrderNumber() + ".");
        return toResponse(request, order);
    }

    // ---- Internals ----

    /** Parses the return reason, turning an unknown value into a 400 rather than an unhandled 500. */
    private ReturnReason parseReason(String reason) {
        try {
            return ReturnReason.valueOf(reason);
        } catch (IllegalArgumentException | NullPointerException invalid) {
            throw new BadRequestException("Unknown return reason: " + reason);
        }
    }

    private void assertEligible(Order order) {
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new BadRequestException("Only delivered orders can be returned");
        }
        Instant deliveredAt = deliveredAt(order);
        if (deliveredAt == null || deliveredAt.plus(Duration.ofDays(windowDays)).isBefore(Instant.now())) {
            throw new BadRequestException("The return window has closed");
        }
    }

    private Instant deliveredAt(Order order) {
        Instant delivered = null;
        for (OrderStatusHistory h : orderHistoryRepository.findByOrderIdOrderByCreatedAtAsc(order.getId())) {
            if (h.getToStatus() == OrderStatus.DELIVERED) {
                delivered = h.getCreatedAt();
            }
        }
        return delivered;
    }

    private boolean alreadyInActiveReturn(UUID orderItemId) {
        for (ReturnRequestItem existing : itemRepository.findByOrderItemId(orderItemId)) {
            ReturnStatus status = requestRepository.findById(existing.getReturnRequestId())
                    .map(ReturnRequest::getStatus).orElse(ReturnStatus.REJECTED);
            if (status != ReturnStatus.REJECTED && status != ReturnStatus.CANCELLED) {
                return true;
            }
        }
        return false;
    }

    private ReturnRequest require(UUID returnId) {
        return requestRepository.findById(returnId).orElseThrow(() -> new NotFoundException("Return not found"));
    }

    private ReturnRequest requireOwned(UUID userId, UUID returnId) {
        ReturnRequest request = require(returnId);
        Order order = orderRepository.findById(request.getOrderId()).orElse(null);
        if (order == null || order.getUserId() == null || !order.getUserId().equals(userId)) {
            throw new NotFoundException("Return not found"); // do not leak existence
        }
        return request;
    }

    private ReturnResponse toResponse(ReturnRequest request, Order order) {
        List<ReturnItemLine> items = new ArrayList<>();
        for (ReturnRequestItem line : itemRepository.findByReturnRequestId(request.getId())) {
            OrderItem item = orderItemRepository.findById(line.getOrderItemId()).orElse(null);
            if (item != null) {
                items.add(new ReturnItemLine(item.getId(), item.getProductNameSnapshot(), item.getSkuSnapshot(),
                        line.getQuantity(), item.getUnitPrice()));
            }
        }
        List<StatusEntry> history = historyRepository.findByReturnRequestIdOrderByCreatedAtAsc(request.getId()).stream()
                .map(h -> new StatusEntry(h.getFromStatus() == null ? null : h.getFromStatus().name(),
                        h.getToStatus().name(), h.getChangedBy(), h.getNote(), h.getCreatedAt()))
                .toList();
        List<String> allowed = stateMachine.allowedFrom(request.getStatus()).stream().map(Enum::name).sorted().toList();
        return new ReturnResponse(request.getId(), order.getOrderNumber(), request.getStatus().name(),
                request.getReason().name(), request.getCustomerNote(), request.getAdminNote(),
                request.getRefundAmount(), request.getRequestedAt(), items, history, allowed);
    }

    private void enqueueEmail(String type, Order order, String heading, String intro) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("storeName", storeName);
        payload.put("heading", heading);
        payload.put("intro", intro);
        payload.put("orderNumber", order.getOrderNumber());
        payload.put("link", frontendBaseUrl + "/shop/track?order=" + order.getOrderNumber());
        notificationService.enqueue(type, order.getCustomerEmail(), heading + " — " + order.getOrderNumber(), payload);
    }
}
