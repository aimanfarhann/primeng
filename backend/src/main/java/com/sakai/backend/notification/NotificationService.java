package com.sakai.backend.notification;

import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Queues transactional email. {@link #enqueue} runs in the caller's transaction
 * (MANDATORY) so the outbox row commits atomically with the triggering business
 * event — the message is durably queued or not at all, and sending never blocks
 * or fails that transaction.
 */
@Service
public class NotificationService {

    private final NotificationOutboxRepository outboxRepository;

    public NotificationService(NotificationOutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(String type, String recipient, String subject, Map<String, Object> payload) {
        outboxRepository.save(new NotificationOutbox(type, recipient, subject, payload, Instant.now()));
    }
}
