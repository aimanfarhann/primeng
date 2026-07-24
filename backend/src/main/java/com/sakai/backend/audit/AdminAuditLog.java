package com.sakai.backend.audit;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Append-only record of an admin mutation. Written by {@code AuditInterceptor}. */
@Entity
@Table(name = "admin_audit_log")
public class AdminAuditLog extends BaseEntity {

    @Column(name = "admin_user_id")
    private UUID adminUserId;

    @Column(name = "admin_email", length = 320)
    private String adminEmail;

    @Column(nullable = false, length = 16)
    private String action;

    @Column(nullable = false, length = 512)
    private String path;

    @Column(name = "entity_type", length = 64)
    private String entityType;

    @Column(name = "entity_id", length = 128)
    private String entityId;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(length = 64)
    private String ip;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> detail;

    protected AdminAuditLog() {
    }

    public AdminAuditLog(UUID adminUserId, String adminEmail, String action, String path, String entityType,
                         String entityId, Integer statusCode, String ip, Map<String, Object> detail) {
        this.adminUserId = adminUserId;
        this.adminEmail = adminEmail;
        this.action = action;
        this.path = path;
        this.entityType = entityType;
        this.entityId = entityId;
        this.statusCode = statusCode;
        this.ip = ip;
        this.detail = detail;
    }

    public UUID getAdminUserId() {
        return adminUserId;
    }

    public String getAdminEmail() {
        return adminEmail;
    }

    public String getAction() {
        return action;
    }

    public String getPath() {
        return path;
    }

    public String getEntityType() {
        return entityType;
    }

    public String getEntityId() {
        return entityId;
    }

    public Integer getStatusCode() {
        return statusCode;
    }

    public String getIp() {
        return ip;
    }
}
