package com.sakai.backend.audit;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    public record AuditEntry(UUID id, String adminEmail, String action, String path, String entityType,
                             String entityId, Integer statusCode, String ip, java.time.Instant at) {
    }

    private final AdminAuditLogRepository repository;

    public AuditService(AdminAuditLogRepository repository) {
        this.repository = repository;
    }

    /** Independent transaction so an audit write never affects the audited request. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AdminAuditLog log) {
        repository.save(log);
    }

    @Transactional(readOnly = true)
    public Page<AuditEntry> list(String entityType, UUID adminUserId, Pageable pageable) {
        Page<AdminAuditLog> page;
        if (entityType != null && !entityType.isBlank()) {
            page = repository.findByEntityTypeOrderByCreatedAtDesc(entityType, pageable);
        } else if (adminUserId != null) {
            page = repository.findByAdminUserIdOrderByCreatedAtDesc(adminUserId, pageable);
        } else {
            page = repository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return page.map(a -> new AuditEntry(a.getId(), a.getAdminEmail(), a.getAction(), a.getPath(),
                a.getEntityType(), a.getEntityId(), a.getStatusCode(), a.getIp(), a.getCreatedAt()));
    }
}
