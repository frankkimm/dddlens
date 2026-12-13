package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.ConfigurationRead;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.context.BoundedContext;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.context.InternalPartitionRelation;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Participant of the system: an application of the workspace or an external system.
 */
public sealed interface SystemParticipant permits SystemParticipant.ApplicationParticipant,
        SystemParticipant.ExternalParticipant {

    /**
     * Unique name in the workspace.
     *
     * @return the name
     */
    String name();

    /**
     * Returns the declared classification.
     *
     * @return the classification, {@code null} if none
     */
    Classification classification();

    /**
     * Application of the workspace with the interfaces it offers and uses.
     *
     * @param name    name of the application
     * @param failure why the application was not analysed, or {@code null} if it was
     * @param offered offered interfaces, sorted by interface
     * @param clients         used interfaces, sorted by client
     * @param classification  declared classification of the application, or {@code null}
     * @param boundedContexts bounded contexts of the application in the order of their declaration; one implicit
     *                        bounded context named after the application if it declares none
     * @param contextRelations relationships between the bounded contexts of the application
     * @param channels         message channels the application receives from or sends to, sorted
     * @param database         how the application accesses the database found in its code, or {@code null} if it
     *                         accesses none or the workspace declares its database
     * @param handoverPaths    paths of handovers over tables to the channels the application sends to
     * @param configuration    keys of the configuration the application reads, from its code and from placeholders
     *                         in its configuration files, sorted by key
     */
    record ApplicationParticipant(String name, String failure, List<OfferedInterface> offered,
            List<UsedInterface> clients, Classification classification, List<BoundedContext> boundedContexts,
            List<InternalPartitionRelation> contextRelations, List<MessageChannel> channels, DatabaseUse database,
            List<HandoverDerivation.HandoverPath> handoverPaths, List<ConfigurationRead> configuration)
            implements SystemParticipant {

        /**
         * Creates an application without the keys of its configuration.
         *
         * @param name             name
         * @param failure          failure or {@code null}
         * @param offered          offered interfaces
         * @param clients          clients
         * @param classification   classification or {@code null}
         * @param boundedContexts  bounded contexts
         * @param contextRelations relationships
         * @param channels         channels
         * @param database         database access or {@code null}
         * @param handoverPaths    paths of handovers
         */
        public ApplicationParticipant(final String name, final String failure, final List<OfferedInterface> offered,
                final List<UsedInterface> clients, final Classification classification,
                final List<BoundedContext> boundedContexts, final List<InternalPartitionRelation> contextRelations,
                final List<MessageChannel> channels, final DatabaseUse database,
                final List<HandoverDerivation.HandoverPath> handoverPaths) {
            this(name, failure, offered, clients, classification, boundedContexts, contextRelations, channels,
                database, handoverPaths, null);
        }

        /**
         * Returns this application with the keys of the configuration it reads.
         *
         * @param read the keys
         * @return the application
         */
        public ApplicationParticipant withConfiguration(final List<ConfigurationRead> read) {
            return new ApplicationParticipant(name, failure, offered, clients, classification, boundedContexts,
                contextRelations, channels, database, handoverPaths, read);
        }

        /**
         * Creates an application without paths of handovers.
         *
         * @param name             name
         * @param failure          failure or {@code null}
         * @param offered          offered interfaces
         * @param clients          clients
         * @param classification   classification or {@code null}
         * @param boundedContexts  bounded contexts
         * @param contextRelations relationships
         * @param channels         channels
         * @param database         database access or {@code null}
         */
        public ApplicationParticipant(final String name, final String failure, final List<OfferedInterface> offered,
                final List<UsedInterface> clients, final Classification classification,
                final List<BoundedContext> boundedContexts, final List<InternalPartitionRelation> contextRelations,
                final List<MessageChannel> channels, final DatabaseUse database) {
            this(name, failure, offered, clients, classification, boundedContexts, contextRelations, channels,
                database, null);
        }

        /**
         * Returns this application with the paths of handovers to its channels.
         *
         * @param paths the paths
         * @return the application
         */
        public ApplicationParticipant withHandoverPaths(final List<HandoverDerivation.HandoverPath> paths) {
            return new ApplicationParticipant(name, failure, offered, clients, classification, boundedContexts,
                contextRelations, channels, database, paths, configuration);
        }

        /** Appended to the name of an application to name the database found in its code. */
        public static final String DATABASE_SUFFIX = " database";

        /**
         * Validates the components and sorts the lists.
         *
         * @param name            name
         * @param failure         failure or {@code null}
         * @param offered         offered interfaces; {@code null} becomes empty
         * @param clients         clients; {@code null} becomes empty
         * @param classification  classification or {@code null}
         * @param boundedContexts bounded contexts; {@code null} or empty becomes the implicit one
         * @param contextRelations relationships; {@code null} becomes empty
         * @param channels         channels; {@code null} becomes empty
         * @param database         database access or {@code null}
         * @param handoverPaths    paths of handovers; {@code null} becomes empty
         * @param configuration    keys of the configuration; {@code null} becomes empty
         */
        public ApplicationParticipant {
            configuration = configuration == null ? List.of() : configuration.stream().sorted().toList();
            handoverPaths = handoverPaths == null ? List.of() : List.copyOf(handoverPaths);
            channels = channels == null ? List.of() : channels.stream().sorted().toList();
            Objects.requireNonNull(name, "name");
            offered = offered == null ? List.of()
                : offered.stream().sorted(Comparator.comparing(OfferedInterface::type)
                    .thenComparing(OfferedInterface::adapter)).toList();
            clients = clients == null ? List.of()
                : clients.stream().sorted(Comparator.comparing(UsedInterface::client)
                    .thenComparing(UsedInterface::adapter)).toList();
            boundedContexts = boundedContexts == null || boundedContexts.isEmpty()
                ? List.of(BoundedContext.implicit(name, classification)) : List.copyOf(boundedContexts);
            contextRelations = contextRelations == null ? List.of() : contextRelations.stream().sorted().toList();
        }

        /**
         * Creates an application without classification and declared bounded contexts.
         *
         * @param name    name
         * @param failure failure or {@code null}
         * @param offered offered interfaces
         * @param clients clients
         */
        public ApplicationParticipant(final String name, final String failure, final List<OfferedInterface> offered,
                final List<UsedInterface> clients) {
            this(name, failure, offered, clients, null, null, null, null, null);
        }

        /**
         * Creates an application without channels and database.
         *
         * @param name             name
         * @param failure          failure or {@code null}
         * @param offered          offered interfaces
         * @param clients          clients
         * @param classification   classification or {@code null}
         * @param boundedContexts  bounded contexts or {@code null}
         * @param contextRelations relationships or {@code null}
         */
        public ApplicationParticipant(final String name, final String failure, final List<OfferedInterface> offered,
                final List<UsedInterface> clients, final Classification classification,
                final List<BoundedContext> boundedContexts, final List<InternalPartitionRelation> contextRelations) {
            this(name, failure, offered, clients, classification, boundedContexts, contextRelations, null, null);
        }

        /**
         * Name of the database found in the code of the application.
         *
         * @return the name, e.g. {@code orders database}; empty if no database is shown for it
         */
        public java.util.Optional<String> databaseName() {
            return database == null ? java.util.Optional.empty() : java.util.Optional.of(name + DATABASE_SUFFIX);
        }

        /**
         * Creates an application without relationships between its bounded contexts.
         *
         * @param name            name
         * @param failure         failure or {@code null}
         * @param offered         offered interfaces
         * @param clients         clients
         * @param classification  classification or {@code null}
         * @param boundedContexts bounded contexts or {@code null}
         */
        public ApplicationParticipant(final String name, final String failure, final List<OfferedInterface> offered,
                final List<UsedInterface> clients, final Classification classification,
                final List<BoundedContext> boundedContexts) {
            this(name, failure, offered, clients, classification, boundedContexts, null, null, null);
        }

        /**
         * Tells whether the application is drawn as frame with several bounded contexts.
         *
         * @return {@code true} with more than one bounded context
         */
        public boolean framed() {
            return boundedContexts.size() > 1;
        }

        /**
         * Whether the application was analysed.
         *
         * @return {@code true} if its model is known
         */
        public boolean analysed() {
            return failure == null;
        }
    }

    /**
     * External system declared in the workspace file.
     *
     * @param system the declaration
     */
    record ExternalParticipant(ExternalSystem system) implements SystemParticipant {

        /**
         * Validates the component.
         *
         * @param system the declaration
         */
        public ExternalParticipant {
            Objects.requireNonNull(system, "system");
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String name() {
            return system.name();
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public Classification classification() {
            return system.classification();
        }
    }
}
