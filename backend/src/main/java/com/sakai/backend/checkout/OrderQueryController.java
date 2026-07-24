package com.sakai.backend.checkout;

import com.sakai.backend.auth.CurrentUserProvider;
import com.sakai.backend.checkout.dto.CheckoutDtos.OrderResponse;
import com.sakai.backend.common.exception.NotFoundException;
import com.sakai.backend.invoice.InvoiceService;
import com.sakai.backend.order.Order;
import com.sakai.backend.order.OrderRepository;
import com.sakai.backend.payment.Payment;
import com.sakai.backend.payment.PaymentRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final OrderLookupRateLimiter lookupRateLimiter;
    private final InvoiceService invoiceService;

    public OrderQueryController(OrderRepository orderRepository, PaymentRepository paymentRepository,
                                CheckoutService checkoutService, CurrentUserProvider currentUserProvider,
                                OrderLookupRateLimiter lookupRateLimiter, InvoiceService invoiceService) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.checkoutService = checkoutService;
        this.currentUserProvider = currentUserProvider;
        this.lookupRateLimiter = lookupRateLimiter;
        this.invoiceService = invoiceService;
    }

    public record OrderStatusResponse(String orderNumber, String orderStatus, String paymentStatus) {
    }

    public record LookupRequest(@NotBlank String orderNumber, @NotBlank @Email String email) {
    }

    /**
     * Guest order lookup: returns the order only when order number AND email match.
     * Any mismatch is a 404 (never reveals which field was wrong). Rate limited per IP.
     */
    @PostMapping("/api/orders/lookup")
    public OrderResponse lookup(@Valid @RequestBody LookupRequest request, HttpServletRequest http) {
        lookupRateLimiter.check(clientIp(http));
        Order order = orderRepository.findByOrderNumber(request.orderNumber().trim())
                .filter(o -> o.getCustomerEmail().equalsIgnoreCase(request.email().trim()))
                .orElseThrow(() -> new NotFoundException("Order not found"));
        return checkoutService.toOrderResponse(order, null);
    }

    private String clientIp(HttpServletRequest http) {
        String forwarded = http.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return http.getRemoteAddr();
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

    /** The customer's own invoice PDF. Another user's order is a 404, never leaking existence. */
    @GetMapping(value = "/api/me/orders/{orderNumber}/invoice.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> myOrderInvoice(@PathVariable String orderNumber) {
        UUID userId = currentUserProvider.require().getId();
        Order order = orderRepository.findByOrderNumberAndUserId(orderNumber, userId)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"INV-" + orderNumber + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(invoiceService.render(order));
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
