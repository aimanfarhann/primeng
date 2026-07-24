package com.sakai.backend.admin;

import com.sakai.backend.returns.ReturnService;
import com.sakai.backend.returns.ReturnStatus;
import com.sakai.backend.returns.dto.ReturnDtos.AdminReturnSummary;
import com.sakai.backend.returns.dto.ReturnDtos.ReturnResponse;
import com.sakai.backend.returns.dto.ReturnDtos.TransitionInput;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin return queue: browse, approve/reject, mark received, refund. */
@RestController
@RequestMapping("/api/admin/returns")
@PreAuthorize("hasRole('ADMIN')")
public class AdminReturnController {

    private final ReturnService returnService;

    public AdminReturnController(ReturnService returnService) {
        this.returnService = returnService;
    }

    @GetMapping
    public Page<AdminReturnSummary> list(@RequestParam(required = false) ReturnStatus status, Pageable pageable) {
        return returnService.list(status, pageable);
    }

    @GetMapping("/{id}")
    public ReturnResponse detail(@PathVariable UUID id) {
        return returnService.detail(id);
    }

    @PostMapping("/{id}/approve")
    public ReturnResponse approve(@PathVariable UUID id, @RequestBody(required = false) TransitionInput input) {
        return returnService.approve(id, input == null ? null : input.note());
    }

    @PostMapping("/{id}/reject")
    public ReturnResponse reject(@PathVariable UUID id, @RequestBody(required = false) TransitionInput input) {
        return returnService.reject(id, input == null ? null : input.note());
    }

    @PostMapping("/{id}/receive")
    public ReturnResponse receive(@PathVariable UUID id) {
        return returnService.markReceived(id);
    }

    @PostMapping("/{id}/refund")
    public ReturnResponse refund(@PathVariable UUID id) {
        return returnService.refund(id);
    }
}
