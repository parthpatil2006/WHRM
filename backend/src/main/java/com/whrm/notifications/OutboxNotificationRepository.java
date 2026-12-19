package com.whrm.notifications;

import com.whrm.notifications.OutboxNotification.Status;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Spring Data repository for OutboxNotification entities. */
@Repository
public interface OutboxNotificationRepository extends JpaRepository<OutboxNotification, UUID> {

    /** Find pending or retryable failed notifications ordered oldest first. */
    List<OutboxNotification> findByStatusInAndAttemptsLessThanOrderByCreatedAtAsc(
            Collection<Status> statuses, int maxAttempts, Pageable pageable);
}
