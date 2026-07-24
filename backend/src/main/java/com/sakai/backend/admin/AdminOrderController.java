package com.sakai.backend.admin;

import com.sakai.backend.common.exception.BadRequestException;
import com.sakai.backend.order.OrderAdminService;
import com.sakai.backend.order.OrderStatus;
import com.sakai.backend.order.dto.AdminOrderDtos.OrderAdminDetail;
import com.sakai.backend.order.dto.AdminOrderDtos.OrderAdminSummary;
import com.sakai.backend.order.dto.AdminOrderDtos.RefundRequest;
import com.sakai.backend.order.dto.AdminOrderDtos.TransitionRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/orders")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrderController {

    private final OrderAdminService orderAdminService;

    public AdminOrderController(OrderAdminService orderAdminService) {
        this.orderAdminService = orderAdminService;
    }

    @GetMapping
    public Page<OrderAdminSummary> list(@RequestParam(required = false) String status, Pageable pageable) {
        OrderStatus filter = (status == null || status.isBlank()) ? null : parseStatus(status);
        return orderAdminService.list(filter, pageable);
    }

    @GetMapping("/{orderNumber}")
    public OrderAdminDetail get(@PathVariable String orderNumber) {
        return orderAdminService.detail(orderNumber);
    }

    @GetMapping(value = "/{orderNumber}/invoice.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> invoice(@PathVariable String orderNumber) {
        byte[] pdf = orderAdminService.invoicePdf(orderNumber);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"INV-" + orderNumber + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @PostMapping("/{orderNumber}/transition")
    public OrderAdminDetail transition(@PathVariable String orderNumber,
                                       @Valid @RequestBody TransitionRequest request,
                                       Authentication authentication) {
        return orderAdminService.transition(orderNumber, parseStatus(request.targetStatus()),
                authentication.getName(), request.reason(), request.carrier(), request.trackingNumber());
    }

    @PostMapping("/{orderNumber}/refund")
    public OrderAdminDetail refund(@PathVariable String orderNumber,
                                   @RequestBody(required = false) RefundRequest request,
                                   Authentication authentication) {
        boolean restock = request != null && request.restock();
        String reason = request == null ? null : request.reason();
        return orderAdminService.refund(orderNumber, authentication.getName(), restock, reason);
    }

    private OrderStatus parseStatus(String status) {
        try {
            return OrderStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Unknown order status: " + status);
        }
    }
}
