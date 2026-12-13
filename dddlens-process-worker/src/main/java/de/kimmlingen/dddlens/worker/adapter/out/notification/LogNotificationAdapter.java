package de.kimmlingen.dddlens.worker.adapter.out.notification;

import de.kimmlingen.dddlens.worker.application.port.out.NotificationPort;

/**
 * Writes notifications to the log of the worker, where the operations of the installation pick them up.
 */
public class LogNotificationAdapter implements NotificationPort {

    private static final System.Logger LOG = System.getLogger(LogNotificationAdapter.class.getName());

    /**
     * Creates the adapter.
     */
    public LogNotificationAdapter() {
        // nothing to prepare
    }

    @Override
    public void send(final String subject, final String text) {
        LOG.log(System.Logger.Level.WARNING, "{0}\n{1}", subject, text);
    }
}
