package com.sakai.backend.inventory;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockReservationRepository extends JpaRepository<StockReservation, UUID> {

    List<StockReservation> findByStatusAndExpiresAtBefore(ReservationStatus status, Instant cutoff);

    List<StockReservation> findByReferenceTypeAndReferenceIdAndStatus(String referenceType, UUID referenceId, ReservationStatus status);
}
