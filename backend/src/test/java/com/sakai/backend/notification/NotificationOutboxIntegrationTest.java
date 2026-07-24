package com.sakai.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.sakai.backend.email.EmailService;
import com.sakai.backend.support.AbstractIntegrationTest;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Phase 10: the outbox drain retries a failed send with backoff and delivers on a
 * later attempt — a dead SMTP never loses the message, and a business transaction
 * is never rolled back by email.
 */
class NotificationOutboxIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private OutboxDrainJob drainJob;
    @Autowired
    private NotificationOutboxRepository outboxRepository;

    @MockitoBean
    private EmailService emailService;
    @MockitoBean
    private NotificationRenderer renderer;

    @Test
    void failedSendIsRetriedWithBackoffThenSucceeds() {
        when(renderer.render(any(), any())).thenReturn(new NotificationRenderer.Rendered("<html>x</html>", "x"));
        // First send throws (SMTP down), second succeeds.
        doThrow(new RuntimeException("smtp down")).doNothing()
                .when(emailService).sendHtml(anyString(), anyString(), anyString(), anyString());

        NotificationOutbox row = outboxRepository.save(new NotificationOutbox(
                "ORDER_PLACED", "buyer@test.dev", "Order received", Map.of("orderNumber", "X"), Instant.now()));

        // Attempt 1 fails → back to PENDING, attempt counted, next attempt pushed into the future.
        drainJob.processOne(row.getId());
        NotificationOutbox afterFail = outboxRepository.findById(row.getId()).orElseThrow();
        assertThat(afterFail.getStatus()).isEqualTo(NotificationStatus.PENDING);
        assertThat(afterFail.getAttempts()).isEqualTo(1);
        assertThat(afterFail.getNextAttemptAt()).isAfter(Instant.now());
        assertThat(afterFail.getLastError()).contains("smtp down");

        // Attempt 2 succeeds → SENT.
        drainJob.processOne(row.getId());
        assertThat(outboxRepository.findById(row.getId()).orElseThrow().getStatus())
                .isEqualTo(NotificationStatus.SENT);
    }
}
