package com.sakai.backend.idempotency;

import com.sakai.backend.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "idempotency_keys")
public class IdempotencyKey extends BaseEntity {

    @Column(name = "idem_key", nullable = false)
    private String idemKey;

    @Column(nullable = false, length = 64)
    private String scope;

    @Column(name = "request_hash", nullable = false, length = 128)
    private String requestHash;

    @Column(name = "response_body", columnDefinition = "text")
    private String responseBody;

    @Column(name = "response_status", nullable = false)
    private int responseStatus;

    protected IdempotencyKey() {
    }

    public IdempotencyKey(String idemKey, String scope, String requestHash, String responseBody, int responseStatus) {
        this.idemKey = idemKey;
        this.scope = scope;
        this.requestHash = requestHash;
        this.responseBody = responseBody;
        this.responseStatus = responseStatus;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public String getResponseBody() {
        return responseBody;
    }

    public int getResponseStatus() {
        return responseStatus;
    }
}
