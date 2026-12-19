package com.whrm.notifications;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Queues outbound notifications into the transactional outbox table. */
@Service
public class OutboxService {

    private static final Logger log = LoggerFactory.getLogger(OutboxService.class);

    private final OutboxNotificationRepository repository;

    /** Constructor injection. */
    public OutboxService(OutboxNotificationRepository repository) {
        this.repository = repository;
    }

    /** Queue an email notification in the current database transaction. */
    @Transactional(propagation = Propagation.REQUIRED)
    public void queue(String recipient, String subject, String body) {
        queue("EMAIL", recipient, subject, body);
    }

    /** Queue a notification for a specific channel in the current transaction. */
    @Transactional(propagation = Propagation.REQUIRED)
    public void queue(String channel, String recipient, String subject, String body) {
        if (recipient == null || recipient.isBlank()) {
            return;
        }
        OutboxNotification notification = new OutboxNotification();
        notification.setChannel(channel);
        notification.setRecipient(recipient);
        notification.setSubject(subject);
        notification.setBody(body);
        repository.save(notification);
        log.info("Queued outbox notification channel={} subject={}", channel, subject);
    }
}
