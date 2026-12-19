package com.whrm.notifications;

import com.whrm.notifications.OutboxNotification.Status;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Scheduled outbox worker dispatching queued notifications with exponential back-off. */
@Component
public class OutboxWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxWorker.class);
    private static final int MAX_ATTEMPTS = 5;
    private static final int BATCH_SIZE = 50;

    private final OutboxNotificationRepository repository;
    private final Map<String, NotificationChannel> channels;

    /** Constructor injection. */
    public OutboxWorker(
            OutboxNotificationRepository repository,
            List<NotificationChannel> channelBeans) {
        this.repository = repository;
        this.channels = channelBeans.stream()
                .collect(Collectors.toMap(NotificationChannel::getChannelType, Function.identity()));
    }

    /** Poll and send pending/retryable notifications every 30 seconds. */
    @Scheduled(fixedRate = 30000)
    @Transactional
    public void dispatchPending() {
        List<OutboxNotification> batch = repository
                .findByStatusInAndAttemptsLessThanOrderByCreatedAtAsc(
                        List.of(Status.PENDING, Status.FAILED),
                        MAX_ATTEMPTS,
                        PageRequest.of(0, BATCH_SIZE));

        OffsetDateTime now = OffsetDateTime.now();
        for (OutboxNotification notification : batch) {
            if (!isDueForAttempt(notification, now)) {
                continue;
            }
            processOne(notification, now);
        }
    }

    private boolean isDueForAttempt(OutboxNotification n, OffsetDateTime now) {
        if (n.getAttempts() == 0 || n.getLastAttemptedAt() == null) {
            return true;
        }
        // Exponential back-off: 1m, 2m, 4m, 8m
        long delayMinutes = 1L << Math.max(0, n.getAttempts() - 1);
        return !n.getLastAttemptedAt().plus(Duration.ofMinutes(delayMinutes)).isAfter(now);
    }

    private void processOne(OutboxNotification notification, OffsetDateTime now) {
        NotificationChannel channel = channels.get(notification.getChannel());
        notification.setAttempts(notification.getAttempts() + 1);
        notification.setLastAttemptedAt(now);

        if (channel == null) {
            notification.setStatus(Status.FAILED);
            notification.setErrorMessage("Unsupported channel: " + notification.getChannel());
            repository.save(notification);
            return;
        }

        try {
            channel.send(notification);
            notification.setStatus(Status.SENT);
            notification.setSentAt(now);
            notification.setErrorMessage(null);
        } catch (RuntimeException ex) {
            notification.setStatus(Status.FAILED);
            notification.setErrorMessage(ex.getMessage());
            log.warn("Outbox delivery failed id={} attempts={}: {}",
                    notification.getId(), notification.getAttempts(), ex.getMessage());
        }
        repository.save(notification);
    }
}
