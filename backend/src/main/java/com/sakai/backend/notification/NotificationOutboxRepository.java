package com.sakai.backend.notification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, UUID> {

    /** Due, unsent notifications, oldest first. */
    @Query("select o from NotificationOutbox o where o.status = com.sakai.backend.notification.NotificationStatus.PENDING "
            + "and o.nextAttemptAt <= :now order by o.nextAttemptAt asc")
    List<NotificationOutbox> findDue(@Param("now") Instant now, Pageable pageable);

    long countByStatus(NotificationStatus status);

    long countByRecipientAndType(String recipient, String type);
}
