package de.kimmlingen.dddlens.worker.application.steps;

import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import de.kimmlingen.dddlens.worker.application.port.out.NotificationPort;
import java.util.Map;
import java.util.Objects;

/**
 * Tells that a run failed, with the last lines of the log of the web UI server.
 */
public class NotifyStep implements DocumentationStep {

    private final DddlensPort dddlens;

    private final NotificationPort notification;

    /**
     * Creates the step.
     *
     * @param dddlens      the web UI of dddlens
     * @param notification where notifications go
     */
    public NotifyStep(final DddlensPort dddlens, final NotificationPort notification) {
        this.dddlens = Objects.requireNonNull(dddlens, "dddlens");
        this.notification = Objects.requireNonNull(notification, "notification");
    }

    @Override
    public String type() {
        return PREFIX + "run.notify";
    }

    @Override
    public Map<String, Object> perform(final Map<String, Object> variables) {
        final String application = DocumentationStep.text(variables, "anwendung", "?");
        notification.send("Lauf der Architekturdokumentation fehlgeschlagen: " + application, dddlens.serverLog());
        return Map.of();
    }
}
