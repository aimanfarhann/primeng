package com.sakai.backend.inventory;

import com.sakai.backend.common.exception.NotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns all stock mutations. Reservations use optimistic locking on
 * {@link InventoryItem} with bounded retry, so concurrent buyers of the last
 * units resolve to exactly the available count with no oversell. Every mutation
 * writes a {@link StockMovement} audit row.
 *
 * <p>Single-attempt mutations run in their own {@code REQUIRES_NEW} transaction
 * (invoked through the injected self-proxy) so a version conflict rolls back
 * just that attempt and the caller can retry on a fresh read.
 */
@Service
public class InventoryService {

    private static final int MAX_ATTEMPTS = 100;

    private final InventoryItemRepository inventoryRepository;
    private final StockMovementRepository movementRepository;
    private final StockReservationRepository reservationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final InventoryService self;

    public InventoryService(
            InventoryItemRepository inventoryRepository,
            StockMovementRepository movementRepository,
            StockReservationRepository reservationRepository,
            ApplicationEventPublisher eventPublisher,
            @Lazy InventoryService self) {
        this.inventoryRepository = inventoryRepository;
        this.movementRepository = movementRepository;
        this.reservationRepository = reservationRepository;
        this.eventPublisher = eventPublisher;
        this.self = self;
    }

    /** Fires a back-in-stock event when available crosses 0 → positive within the current transaction. */
    private void publishIfReplenished(UUID variantId, int availableBefore, int availableAfter) {
        if (availableBefore == 0 && availableAfter > 0) {
            eventPublisher.publishEvent(new StockReplenishedEvent(variantId));
        }
    }

    // ---- Public API (with retry) ----

    public StockReservation reserve(UUID variantId, int quantity, String referenceType, UUID referenceId, Instant expiresAt) {
        return withRetry(() -> self.reserveOnce(variantId, quantity, referenceType, referenceId, expiresAt));
    }

    public void releaseReservation(UUID reservationId) {
        withRetry(() -> {
            self.releaseOnce(reservationId);
            return null;
        });
    }

    public void releaseByReference(String referenceType, UUID referenceId) {
        List<StockReservation> active = reservationRepository
                .findByReferenceTypeAndReferenceIdAndStatus(referenceType, referenceId, ReservationStatus.ACTIVE);
        for (StockReservation reservation : active) {
            releaseReservation(reservation.getId());
        }
    }

    public void deductByReference(String referenceType, UUID referenceId) {
        List<StockReservation> active = reservationRepository
                .findByReferenceTypeAndReferenceIdAndStatus(referenceType, referenceId, ReservationStatus.ACTIVE);
        for (StockReservation reservation : active) {
            withRetry(() -> {
                self.deductOnce(reservation.getId());
                return null;
            });
        }
    }

    public int releaseExpired(Instant now) {
        List<StockReservation> expired = reservationRepository
                .findByStatusAndExpiresAtBefore(ReservationStatus.ACTIVE, now);
        for (StockReservation reservation : expired) {
            releaseReservation(reservation.getId());
        }
        return expired.size();
    }

    public void receive(UUID variantId, int quantity, String createdBy) {
        withRetry(() -> {
            self.receiveOnce(variantId, quantity, createdBy);
            return null;
        });
    }

    public void adjust(UUID variantId, int delta, String note, String createdBy) {
        withRetry(() -> {
            self.adjustOnce(variantId, delta, note, createdBy);
            return null;
        });
    }

    /**
     * Returns goods to on-hand stock <em>within the caller's transaction</em> and
     * writes a {@link StockMovementType#RETURN} movement. Used by refunds so the
     * restock commits atomically with the order status change — unlike the
     * reservation mutations, this deliberately joins the caller's transaction
     * instead of running in its own {@code REQUIRES_NEW}. Must be called inside a
     * transaction (e.g. from {@code OrderAdminService.refund}).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void restock(UUID variantId, int quantity, String referenceType, UUID referenceId, String createdBy) {
        InventoryItem item = requireItem(variantId);
        int before = item.getAvailable();
        item.receive(quantity);
        inventoryRepository.save(item);
        movementRepository.save(new StockMovement(variantId, StockMovementType.RETURN, quantity,
                referenceType, referenceId, null, createdBy));
        publishIfReplenished(variantId, before, item.getAvailable());
    }

    @Transactional(readOnly = true)
    public InventoryItem getByVariant(UUID variantId) {
        return inventoryRepository.findByVariantId(variantId)
                .orElseThrow(() -> new NotFoundException("No inventory for variant " + variantId));
    }

    // ---- Single-attempt transactional mutations ----

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public StockReservation reserveOnce(UUID variantId, int quantity, String referenceType, UUID referenceId, Instant expiresAt) {
        InventoryItem item = requireItem(variantId);
        item.reserve(quantity); // throws InsufficientStockException if not enough available
        inventoryRepository.saveAndFlush(item); // optimistic-lock check happens here
        movementRepository.save(new StockMovement(variantId, StockMovementType.RESERVE, quantity, referenceType, referenceId, null, null));
        return reservationRepository.save(new StockReservation(variantId, quantity, referenceType, referenceId, expiresAt));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void releaseOnce(UUID reservationId) {
        StockReservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new NotFoundException("Reservation not found"));
        if (!reservation.isActive()) {
            return;
        }
        InventoryItem item = requireItem(reservation.getVariantId());
        int before = item.getAvailable();
        item.release(reservation.getQuantity());
        inventoryRepository.saveAndFlush(item);
        reservation.markReleased();
        reservationRepository.save(reservation);
        movementRepository.save(new StockMovement(reservation.getVariantId(), StockMovementType.RELEASE,
                reservation.getQuantity(), reservation.getReferenceType(), reservation.getReferenceId(), null, null));
        publishIfReplenished(reservation.getVariantId(), before, item.getAvailable());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deductOnce(UUID reservationId) {
        StockReservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new NotFoundException("Reservation not found"));
        if (!reservation.isActive()) {
            return;
        }
        InventoryItem item = requireItem(reservation.getVariantId());
        item.deduct(reservation.getQuantity());
        inventoryRepository.saveAndFlush(item);
        reservation.markDeducted();
        reservationRepository.save(reservation);
        movementRepository.save(new StockMovement(reservation.getVariantId(), StockMovementType.DEDUCT,
                reservation.getQuantity(), reservation.getReferenceType(), reservation.getReferenceId(), null, null));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void receiveOnce(UUID variantId, int quantity, String createdBy) {
        InventoryItem item = requireItem(variantId);
        int before = item.getAvailable();
        item.receive(quantity);
        inventoryRepository.saveAndFlush(item);
        movementRepository.save(new StockMovement(variantId, StockMovementType.RECEIPT, quantity, null, null, null, createdBy));
        publishIfReplenished(variantId, before, item.getAvailable());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void adjustOnce(UUID variantId, int delta, String note, String createdBy) {
        InventoryItem item = requireItem(variantId);
        int before = item.getAvailable();
        item.adjust(delta);
        inventoryRepository.saveAndFlush(item);
        movementRepository.save(new StockMovement(variantId, StockMovementType.ADJUSTMENT, delta, null, null, note, createdBy));
        publishIfReplenished(variantId, before, item.getAvailable());
    }

    private InventoryItem requireItem(UUID variantId) {
        return inventoryRepository.findByVariantId(variantId)
                .orElseThrow(() -> new NotFoundException("No inventory for variant " + variantId));
    }

    /** Retries only on optimistic-lock contention; business failures propagate immediately. */
    private <T> T withRetry(Supplier<T> operation) {
        OptimisticLockingFailureException last = null;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            try {
                return operation.get();
            } catch (OptimisticLockingFailureException contention) {
                last = contention;
                backoff(attempt);
            }
        }
        throw last != null ? last : new IllegalStateException("Stock reservation retries exhausted");
    }

    private void backoff(int attempt) {
        try {
            // Tiny jittered backoff to break livelock between contending threads.
            Thread.sleep(0L, 100_000 + (attempt % 8) * 50_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted during stock reservation retry", e);
        }
    }
}
