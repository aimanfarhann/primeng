package com.sakai.backend.notification;

import com.sakai.backend.email.EmailService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Drains the notification outbox. For each due row: claim it (PENDING → SENDING,
 * guarded by the optimistic-lock version so concurrent drains never double-send),
 * render + send <em>outside</em> any transaction (no DB lock is held during SMTP),
 * then record the result — SENT, or PENDING again with exponential backoff, or
 * FAILED after {@value #MAX_ATTEMPTS} attempts.
 *
 * <p>Idempotent and safe to run concurrently with itself: only PENDING rows are
 * claimable and the claim is a compare-and-set on the version.
 */
@Component
public class OutboxDrainJob {

    private static final Logger log = LoggerFactory.getLogger(OutboxDrainJob.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final long BASE_BACKOFF_MS = 60_000; // 1 min, doubling each attempt
    private static final int BATCH = 50;

    private final NotificationOutboxRepository outboxRepository;
    private final NotificationRenderer renderer;
    private final EmailService emailService;
    private final OutboxDrainJob self;

    public OutboxDrainJob(NotificationOutboxRepository outboxRepository, NotificationRenderer renderer,
                          EmailService emailService, @Lazy OutboxDrainJob self) {
        this.outboxRepository = outboxRepository;
        this.renderer = renderer;
        this.emailService = emailService;
        this.self = self;
    }

    @Scheduled(fixedDelayString = "${app.notifications.drain-interval-ms:15000}",
            initialDelayString = "${app.notifications.drain-initial-delay-ms:5000}")
    public void drain() {
        List<NotificationOutbox> due = outboxRepository.findDue(Instant.now(), PageRequest.of(0, BATCH));
        for (NotificationOutbox row : due) {
            processOne(row.getId());
        }
    }

    /** Package-private for tests: process a single outbox row through claim → send → complete. */
    void processOne(UUID id) {
        NotificationOutbox claimed;
        try {
            claimed = self.claim(id);
        } catch (OptimisticLockingFailureException lostRace) {
            return; // another drain claimed it first
        }
        if (claimed == null) {
            return; // already sent/claimed/failed
        }
        try {
            NotificationRenderer.Rendered rendered = renderer.render(claimed.getType(), claimed.getPayload());
            emailService.sendHtml(claimed.getRecipient(), claimed.getSubject(), rendered.html(), rendered.text());
            self.complete(id, true, null);
        } catch (RuntimeException ex) {
            log.warn("Notification {} send failed (will retry): {}", id, ex.getMessage());
            self.complete(id, false, ex.getMessage());
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public NotificationOutbox claim(UUID id) {
        NotificationOutbox row = outboxRepository.findById(id).orElse(null);
        if (row == null || row.getStatus() != NotificationStatus.PENDING) {
            return null;
        }
        row.claim();
        return outboxRepository.saveAndFlush(row); // version check → throws if concurrently claimed
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(UUID id, boolean success, String error) {
        NotificationOutbox row = outboxRepository.findById(id).orElseThrow();
        if (success) {
            row.markSent();
        } else if (row.getAttempts() + 1 >= MAX_ATTEMPTS) {
            row.markFailed(error);
        } else {
            long backoff = BASE_BACKOFF_MS << row.getAttempts(); // 1, 2, 4, 8 min …
            row.markRetry(error, Instant.now().plusMillis(backoff));
        }
        outboxRepository.save(row);
    }
}
