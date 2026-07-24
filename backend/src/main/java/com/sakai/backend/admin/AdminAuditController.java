package com.sakai.backend.admin;

import com.sakai.backend.audit.AuditService;
import com.sakai.backend.audit.AuditService.AuditEntry;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/audit-log")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAuditController {

    private final AuditService auditService;

    public AdminAuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public Page<AuditEntry> list(@RequestParam(required = false) String entityType,
                                 @RequestParam(required = false) UUID adminUserId,
                                 Pageable pageable) {
        return auditService.list(entityType, adminUserId, pageable);
    }
}
