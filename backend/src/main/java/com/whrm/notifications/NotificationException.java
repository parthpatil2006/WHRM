package com.whrm.notifications;

/** Exception thrown when sending a notification over a channel fails. */
public class NotificationException extends RuntimeException {

    /** Construct with message and cause. */
    public NotificationException(String message, Throwable cause) {
        super(message, cause);
    }

    /** Construct with message. */
    public NotificationException(String message) {
        super(message);
    }
}
