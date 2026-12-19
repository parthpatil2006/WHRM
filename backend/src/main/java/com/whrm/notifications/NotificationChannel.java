package com.whrm.notifications;

/** Transport abstraction for outbound notifications (EMAIL, SMS, PUSH). */
public interface NotificationChannel {

    /** Channel key matching outbox_notifications.channel (e.g. EMAIL). */
    String getChannelType();

    /** Dispatch a notification over this transport. */
    void send(OutboxNotification notification) throws NotificationException;
}
