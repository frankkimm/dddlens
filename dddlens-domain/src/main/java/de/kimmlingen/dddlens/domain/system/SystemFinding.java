package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.finding.Severity;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;

/**
 * Finding of the system overview.
 *
 * @param severity    severity
 * @param category    category
 * @param participant affected application or external system
 * @param subject     client, operation or relationship concerned
 * @param message     explanation in English
 */
public record SystemFinding(Severity severity, Category category, String participant, String subject,
        String message) implements Comparable<SystemFinding> {

    private static final Comparator<SystemFinding> ORDER = Comparator.comparing(SystemFinding::severity)
        .thenComparing(SystemFinding::category).thenComparing(SystemFinding::participant)
        .thenComparing(SystemFinding::subject).thenComparing(SystemFinding::message);

    /**
     * Validates the components.
     *
     * @param severity    severity
     * @param category    category
     * @param participant participant
     * @param subject     subject
     * @param message     message
     */
    public SystemFinding {
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(participant, "participant");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(message, "message");
    }

    /**
     * Creates a finding with the default severity of its category.
     *
     * @param category    category
     * @param participant participant
     * @param subject     subject
     * @param message     message
     * @return the finding
     */
    public static SystemFinding of(final Category category, final String participant, final String subject,
            final String message) {
        return new SystemFinding(category.severity(), category, participant, subject, message);
    }

    /**
     * The finding in strict mode: warnings become errors.
     *
     * @param strict strict mode
     * @return the finding
     */
    public SystemFinding inMode(final boolean strict) {
        return strict && severity == Severity.WARNING
            ? new SystemFinding(Severity.ERROR, category, participant, subject, message) : this;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final SystemFinding other) {
        return ORDER.compare(this, other);
    }

    /**
     * Category of a system finding.
     */
    public enum Category {

        /** A client matches no offered interface and no declaration names its target. */
        UNMATCHED_CLIENT(Severity.WARNING),

        /** An image of a diagram of the system could not be rendered. */
        IMAGE_NOT_RENDERED(Severity.ERROR),

        /** A client matches interfaces of more than one application. */
        AMBIGUOUS_CLIENT(Severity.WARNING),

        /** An operation of a matched client matches no operation of the target. */
        UNMATCHED_OPERATION(Severity.WARNING),

        /** A client declares no HTTP endpoints and no declaration names its target. */
        NO_HTTP_ENDPOINTS(Severity.WARNING),

        /** Suggestions for the kind of a relationship contradict each other. */
        CONFLICTING_SUGGESTIONS(Severity.WARNING),

        /** A declaration refers to an application that was not analysed. */
        TARGET_NOT_ANALYSED(Severity.WARNING),

        /** A declaration names a client or interface that does not exist. */
        UNKNOWN_REFERENCE(Severity.ERROR),

        /** A client only matches interfaces of its own application. */
        SELF_CALL(Severity.INFO),

        /** A declaration replaces a different derived connection. */
        OVERRIDDEN_DERIVATION(Severity.INFO),

        /** An interface of an analysed application has no known consumer in the system. */
        INTERFACE_WITHOUT_CONSUMER(Severity.INFO),

        /** A relationship has neither a declared nor a suggested kind. */
        RELATION_WITHOUT_KIND(Severity.INFO),

        /** A declared concept names an owner that is no system of the workspace. */
        FOREIGN_CONCEPT_OWNER_UNKNOWN(Severity.WARNING),

        /** A planned system is the target of a derived call. */
        PLANNED_SYSTEM_CONNECTED(Severity.INFO),

        /** The target of a client cannot be determined from the code; it stands for a partner system of its own. */
        TARGET_UNKNOWN(Severity.INFO),

        /** The name of a message channel is only known at run time; the channel connects nothing. */
        CHANNEL_UNNAMED(Severity.INFO),

        /** A type of a framework was missing in the sources; the interface of a class could not be recognised. */
        INTERFACE_UNRESOLVED(Severity.INFO),

        /** A frontend read from its sources replaces the external system of the same name and its relations. */
        FRONTEND_REPLACES_EXTERNAL(Severity.INFO),

        /** A frontend of the workspace could not be read; it stands without connections. */
        FRONTEND_NOT_READ(Severity.WARNING),

        /** A contract could not be read completely: a version not read or a reference that cannot be followed. */
        CONTRACT_PROBLEM(Severity.WARNING),

        /** A channel of a contract is used by no application and no external system. */
        CONTRACT_CHANNEL_UNUSED(Severity.INFO),

        /** A channel of the code belongs to no channel of a contract, although the application has contracts. */
        CHANNEL_WITHOUT_CONTRACT(Severity.INFO),

        /** A channel of the code fits several channels of the contracts; it is assigned to none. */
        CHANNEL_AMBIGUOUS(Severity.WARNING),

        /** A message type sent or received in the code is no message of the assigned contract channel. */
        MESSAGE_TYPE_UNMATCHED(Severity.WARNING),

        /** A message of a contract is sent or received by no application. */
        CONTRACT_MESSAGE_UNUSED(Severity.INFO),

        /** Messages are sent to a channel nobody receives from. */
        CHANNEL_WITHOUT_RECEIVER(Severity.INFO),

        /** Sender and receiver of a channel expect different distributions: one to one against one to many. */
        DISTRIBUTION_INCOMPATIBLE(Severity.WARNING),

        /** Several receivers share a channel with one receiver per message; each gets only part of the messages. */
        SHARED_POINT_TO_POINT(Severity.WARNING);

        private final Severity severity;

        Category(final Severity severity) {
            this.severity = severity;
        }

        /**
         * Default severity of the category.
         *
         * @return the severity
         */
        public Severity severity() {
            return severity;
        }

        /**
         * Name for reports and exports, e.g. {@code unmatched-client}.
         *
         * @return the name in kebab case
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }
}
