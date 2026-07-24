package com.sakai.backend.order;

import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.order.dto.AdminOrderDtos.OrderAdminDetail;
import com.sakai.backend.order.dto.AdminOrderDtos.OrderAdminSummary;
import com.sakai.backend.order.dto.AdminOrderDtos.OrderItemLine;
import com.sakai.backend.order.dto.AdminOrderDtos.StatusHistoryEntry;
import com.sakai.backend.payment.Payment;
import com.sakai.backend.payment.PaymentProvider;
import com.sakai.backend.payment.PaymentProvider.RefundResult;
import com.sakai.backend.payment.PaymentRepository;
import com.sakai.backend.payment.PaymentStatus;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin order operations: browse, transition (via the state machine), and refund
 * (payment and order status updated together).
 */
@Service
public class OrderAdminService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final PaymentRepository paymentRepository;
    private final OrderStateMachine stateMachine;
    private final PaymentProvider paymentProvider;

    public OrderAdminService(OrderRepository orderRepository, OrderItemRepository orderItemRepository,
                             OrderStatusHistoryRepository historyRepository, PaymentRepository paymentRepository,
                             OrderStateMachine stateMachine, PaymentProvider paymentProvider) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.paymentRepository = paymentRepository;
        this.stateMachine = stateMachine;
        this.paymentProvider = paymentProvider;
    }

    @Transactional(readOnly = true)
    public Page<OrderAdminSummary> list(OrderStatus status, Pageable pageable) {
        Page<Order> page = status == null ? orderRepository.findAll(pageable) : orderRepository.findByStatus(status, pageable);
        return page.map(o -> new OrderAdminSummary(o.getOrderNumber(), o.getCustomerEmail(), o.getStatus().name(),
                o.getGrandTotal(), o.getCurrency(), o.getPlacedAt()));
    }

    @Transactional(readOnly = true)
    public OrderAdminDetail detail(String orderNumber) {
        return toDetail(require(orderNumber));
    }

    @Transactional
    public OrderAdminDetail transition(String orderNumber, OrderStatus target, String changedBy, String reason) {
        Order order = require(orderNumber);
        stateMachine.transition(order, target, changedBy, reason); // throws 409 on illegal
        return toDetail(order);
    }

    /**
     * Refunds a paid order: the (mock) gateway refund runs, then payment and order
     * status move to REFUNDED in one transaction. The active provider's refund is
     * local; a real HTTP provider would move that call outside the transaction.
     */
    @Transactional
    public OrderAdminDetail refund(String orderNumber, String changedBy) {
        Order order = require(orderNumber);
        Payment payment = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(order.getId())
                .orElseThrow(() -> new BadRequestException("No payment to refund"));
        if (payment.getStatus() != PaymentStatus.PAID) {
            throw new BadRequestException("Only a paid order can be refunded");
        }
        RefundResult result = paymentProvider.refund(payment, order.getGrandTotal());
        if (!result.success()) {
            throw new BadRequestException("Refund failed at the payment gateway");
        }
        payment.markRefunded();
        paymentRepository.save(payment);
        stateMachine.transition(order, OrderStatus.REFUNDED, changedBy, "Refund " + result.reference());
        return toDetail(order);
    }

    private OrderAdminDetail toDetail(Order order) {
        List<OrderItemLine> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .map(i -> new OrderItemLine(i.getSkuSnapshot(), i.getProductNameSnapshot(),
                        i.getVariantAttributesSnapshot(), i.getUnitPrice(), i.getQuantity(), i.getLineTotal()))
                .toList();
        List<StatusHistoryEntry> history = historyRepository.findByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .map(h -> new StatusHistoryEntry(
                        h.getFromStatus() == null ? null : h.getFromStatus().name(),
                        h.getToStatus().name(), h.getChangedBy(), h.getReason(), h.getCreatedAt()))
                .toList();
        String paymentStatus = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(order.getId())
                .map(p -> p.getStatus().name()).orElse("NONE");
        List<String> allowed = stateMachine.allowedFrom(order.getStatus()).stream().map(Enum::name).sorted().toList();

        return new OrderAdminDetail(order.getId(), order.getOrderNumber(), order.getCustomerEmail(),
                order.getStatus().name(), paymentStatus, order.getSubtotal(), order.getDiscountTotal(),
                order.getShippingTotal(), order.getTaxTotal(), order.getGrandTotal(), order.getCurrency(),
                order.getCouponCode(), order.getPlacedAt(), items, history, allowed);
    }

    private Order require(String orderNumber) {
        return orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new NotFoundException("Order not found"));
    }
}
