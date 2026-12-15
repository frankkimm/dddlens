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
        SHARED_POINT_TO_POINT(Severity.WARNING),

        /** The resources of a delivery could not be rendered: the tool reported an error or is not available. */
        DEPLOYMENT_NOT_RENDERED("DDDLENS-160", Severity.ERROR),

        /** A definition refers to a branch, a chart, a file of values or an address that does not exist. */
        DEPLOYMENT_REFERENCE_MISSING("DDDLENS-161", Severity.ERROR),

        /** A file of values next to delivered ones is used by no definition. */
        VALUES_NOT_DELIVERED("DDDLENS-162", Severity.INFO),

        /** Two definitions deliver the same chart into the same namespace. */
        DEPLOYMENT_DUPLICATED("DDDLENS-163", Severity.WARNING),

        /** A delivered workload belongs to no application of the workspace. */
        DEPLOYMENT_UNASSIGNED("DDDLENS-164", Severity.WARNING),

        /** A delivered workload fits several applications of the workspace; it is assigned to none. */
        DEPLOYMENT_AMBIGUOUS("DDDLENS-165", Severity.WARNING),

        /** A property read in the code gets no value in an environment. */
        PROPERTY_WITHOUT_VALUE("DDDLENS-166", Severity.WARNING),

        /** A workload sets no resource limits. */
        WORKLOAD_WITHOUT_LIMITS("DDDLENS-167", Severity.INFO),

        /** A serving workload has no probes. */
        WORKLOAD_WITHOUT_PROBES("DDDLENS-168", Severity.INFO),

        /** An image names no fixed state: no tag, or {@code latest}. */
        IMAGE_WITHOUT_FIXED_STATE("DDDLENS-169", Severity.WARNING),

        /** The selector of a service matches no workload of its delivery. */
        SERVICE_WITHOUT_WORKLOAD("DDDLENS-170", Severity.WARNING),

        /** A rule of an access from outside leads to no operation of the application. */
        ACCESS_WITHOUT_ENDPOINT("DDDLENS-171", Severity.WARNING),

        /** Management endpoints such as health, metrics or an interface browser are reachable from outside. */
        MANAGEMENT_ENDPOINT_EXPOSED("DDDLENS-172", Severity.WARNING),

        /** A call of the code is not permitted by the rules of network and mesh. */
        CALL_WITHOUT_PERMISSION("DDDLENS-173", Severity.WARNING),

        /** A rule of network or mesh permits a call no code makes. */
        PERMISSION_WITHOUT_CALL("DDDLENS-174", Severity.WARNING),

        /** Calls are retried both by the mesh and by the client in the code. */
        RETRY_DUPLICATED("DDDLENS-175", Severity.WARNING),

        /** Calls are limited in time both by the mesh and by the client in the code. */
        TIMEOUT_DUPLICATED("DDDLENS-176", Severity.WARNING),

        /** The catalogue names an interface the code of the application does not offer or use. */
        CATALOG_API_NOT_IN_CODE("DDDLENS-177", Severity.WARNING),

        /** The code offers or uses an interface the catalogue does not name. */
        CODE_API_NOT_IN_CATALOG("DDDLENS-178", Severity.WARNING),

        /** An entry of the catalogue refers to something that does not exist. */
        CATALOG_REFERENCE_MISSING("DDDLENS-179", Severity.WARNING),

        /** The catalogue names an image no delivered workload runs. */
        CATALOG_IMAGE_WITHOUT_WORKLOAD("DDDLENS-180", Severity.WARNING),

        /** A chart depends on a chart that is not in its folder of dependencies; it is rendered without it. */
        CHART_DEPENDENCY_MISSING("DDDLENS-181", Severity.WARNING),

        /**
         * A client matches interfaces of several applications and is connected with the only one that offers all its
         * operations; the others match only some of them.
         */
        CLIENT_TARGET_BY_COVERAGE("DDDLENS-183", Severity.INFO),

        /** An analysed provider carries out an operation of a specification it provides nowhere in its code. */
        CONTRACT_OPERATION_WITHOUT_ENDPOINT("DDDLENS-184", Severity.WARNING),

        /** An application that provides a specification has an endpoint none of its specifications describes. */
        ENDPOINT_WITHOUT_CONTRACT("DDDLENS-185", Severity.INFO),

        /** No client, step of a process or frontend uses a specification, and no application names it as used. */
        CONTRACT_UNUSED("DDDLENS-186", Severity.INFO),

        /** A specification is read, but no analysed application offers it. */
        CONTRACT_WITHOUT_PROVIDER("DDDLENS-187", Severity.INFO),

        /** Several endpoints of a provider fit an operation of a specification in the same way; none is chosen. */
        CONTRACT_AMBIGUOUS("DDDLENS-188", Severity.WARNING),

        /** An application names a specification as used, but none of its clients calls an operation of it. */
        CONSUMED_CONTRACT_WITHOUT_CLIENT("DDDLENS-191", Severity.WARNING),

        /**
         * Nobody names a provider of a specification, and several applications carry out the same largest part of
         * its operations, but not all of them; each stays a provider.
         */
        PROVIDER_AMBIGUOUS("DDDLENS-192", Severity.WARNING),

        /** The workspace names another system for a box than its component in the catalogue; the workspace wins. */
        SYSTEM_DIFFERS_FROM_CATALOG("DDDLENS-189", Severity.INFO),

        /** More systems than colors of the palette: some systems share a color. */
        SYSTEM_COLORS_REPEATED("DDDLENS-190", Severity.INFO);

        private final String code;
        private final Severity severity;

        Category(final Severity severity) {
            this(null, severity);
        }

        Category(final String code, final Severity severity) {
            this.code = code;
            this.severity = severity;
        }

        /**
         * The code of the category, e.g. {@code DDDLENS-160}; categories older than the codes have none.
         *
         * @return the code, if the category has one
         */
        public java.util.Optional<String> code() {
            return java.util.Optional.ofNullable(code);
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
