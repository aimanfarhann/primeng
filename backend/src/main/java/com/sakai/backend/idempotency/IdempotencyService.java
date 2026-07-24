package com.sakai.backend.idempotency;

import com.sakai.backend.common.exception.UnprocessableEntityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Idempotency for unsafe endpoints (spec 5.5). Stores the request hash and the
 * original response per (key, scope). A replay with the same body returns the
 * stored response; a different body under the same key is a 422.
 */
@Service
public class IdempotencyService {

    private final IdempotencyKeyRepository repository;
    private final ObjectMapper objectMapper;

    public IdempotencyService(IdempotencyKeyRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public record StoredResponse(int status, String body) {
    }

    public String hash(Object request) {
        try {
            byte[] json = objectMapper.writeValueAsBytes(request);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(json);
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to hash idempotency request", e);
        }
    }

    public String serialize(Object response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize idempotent response", e);
        }
    }

    @Transactional(readOnly = true)
    public Optional<StoredResponse> findReplay(String key, String scope, String requestHash) {
        return repository.findByIdemKeyAndScope(key, scope).map(record -> {
            if (!record.getRequestHash().equals(requestHash)) {
                throw new UnprocessableEntityException("Idempotency-Key was reused with a different request");
            }
            return new StoredResponse(record.getResponseStatus(), record.getResponseBody());
        });
    }

    @Transactional
    public void save(String key, String scope, String requestHash, int status, String responseBody) {
        repository.save(new IdempotencyKey(key, scope, requestHash, responseBody, status));
    }
}
