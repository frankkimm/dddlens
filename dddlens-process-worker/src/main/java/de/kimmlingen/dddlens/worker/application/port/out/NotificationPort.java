package de.kimmlingen.dddlens.worker.application.port.out;

/**
 * Tells the people who look after the documentation that a run failed.
 */
public interface NotificationPort {

    /**
     * Sends a notification.
     *
     * @param subject what it is about
     * @param text    the details
     */
    void send(String subject, String text);
}
