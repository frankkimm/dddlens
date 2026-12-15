package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * Outbound adapter: implements an outbound port of the application.
 *
 * @param type          the adapter
 * @param genericPort   {@code true} if the adapter implements a port with type arguments; then only the adapter
 *                      shows the concrete types of the operations
 * @param ports         outbound ports the adapter implements
 * @param collaborators clients, repositories and mappers the adapter uses, in field order
 * @param entities      persistence types the adapter itself refers to
 */
public record OutboundAdapterInfo(TypeRef type, boolean genericPort, List<TypeRef> ports,
        List<Collaborator> collaborators, List<TypeRef> entities) {

    /**
     * Validates the components and copies the lists.
     *
     * @param type          the adapter
     * @param genericPort   implements a port with type arguments
     * @param ports         ports; {@code null} becomes empty
     * @param collaborators collaborators; {@code null} becomes empty
     * @param entities      persistence types; {@code null} becomes empty
     */
    public OutboundAdapterInfo {
        Objects.requireNonNull(type, "type");
        ports = ports == null ? List.of() : List.copyOf(ports);
        collaborators = collaborators == null ? List.of() : List.copyOf(collaborators);
        entities = entities == null ? List.of() : List.copyOf(entities);
    }

    /**
     * Something an outbound adapter works with.
     */
    public sealed interface Collaborator permits ClientUse, RepositoryUse, MapperUse {
    }

    /**
     * Client of a partner system used by an adapter.
     *
     * @param client     the client: the declared client interface or the class that calls over HTTP
     * @param operations operations of the client and of the interfaces it extends
     * @param models     models of the partner interface in the operations, in order of appearance
     * @param target     address or configuration key of the partner system as it stands in the code, or
     *                   {@code null} if it is unknown
     * @param name       name of the partner system the client declares, e.g. the name of a Feign client, or
     *                   {@code null}; clients without name are matched as before, those with a name stand for a
     *                   partner system of their own if they match nothing
     * @param style      whether the client is declared as interface or calls programmatically
     * @param resilience what the client does itself when a call fails or takes long
     * @param configKey  key under which the configuration names the partner system, or {@code null}; unlike a
     *                   name it does not make the client a partner system of its own, it only names the partner
     *                   in findings
     */
    public record ClientUse(TypeRef client, List<Operation> operations, List<ModelUse> models, String target,
            String name, ClientStyle style, ClientResilience resilience, String configKey) implements Collaborator {

        /**
         * Validates the components and copies the lists.
         *
         * @param client     the client
         * @param operations operations; {@code null} becomes empty
         * @param models     models; {@code null} becomes empty
         * @param target     address or key or {@code null}; blank becomes {@code null}
         * @param name       name or {@code null}; blank becomes {@code null}
         * @param style      style; {@code null} becomes {@link ClientStyle#DECLARATIVE}
         * @param resilience resilience; {@code null} becomes {@link ClientResilience#NONE}
         * @param configKey  configuration key or {@code null}; blank becomes {@code null}
         */
        public ClientUse {
            Objects.requireNonNull(client, "client");
            operations = operations == null ? List.of() : List.copyOf(operations);
            models = models == null ? List.of() : List.copyOf(models);
            target = target == null || target.isBlank() ? null : target.strip();
            name = name == null || name.isBlank() ? null : name.strip();
            style = style == null ? ClientStyle.DECLARATIVE : style;
            resilience = resilience == null ? ClientResilience.NONE : resilience;
            configKey = configKey == null || configKey.isBlank() ? null : configKey.strip();
        }

        /**
         * Creates a client without configuration key.
         *
         * @param client     the client
         * @param operations operations; {@code null} becomes empty
         * @param models     models; {@code null} becomes empty
         * @param target     address or key or {@code null}
         * @param name       name or {@code null}
         * @param style      style or {@code null}
         * @param resilience resilience or {@code null}
         */
        public ClientUse(final TypeRef client, final List<Operation> operations, final List<ModelUse> models,
                final String target, final String name, final ClientStyle style, final ClientResilience resilience) {
            this(client, operations, models, target, name, style, resilience, null);
        }

        /**
         * Creates a client whose resilience is not known.
         *
         * @param client     the client
         * @param operations operations; {@code null} becomes empty
         * @param models     models; {@code null} becomes empty
         * @param target     address or key or {@code null}
         * @param name       name or {@code null}
         * @param style      style or {@code null}
         */
        public ClientUse(final TypeRef client, final List<Operation> operations, final List<ModelUse> models,
                final String target, final String name, final ClientStyle style) {
            this(client, operations, models, target, name, style, null);
        }

        /**
         * Creates a declared client without name and target, as MicroProfile REST clients are read.
         *
         * @param client     the client
         * @param operations operations; {@code null} becomes empty
         * @param models     models; {@code null} becomes empty
         */
        public ClientUse(final TypeRef client, final List<Operation> operations, final List<ModelUse> models) {
            this(client, operations, models, null, null, ClientStyle.DECLARATIVE);
        }
    }

    /**
     * How a client is written.
     */
    public enum ClientStyle {

        /** Interface with HTTP methods and paths that a framework implements at run time. */
        DECLARATIVE,

        /** Class that calls an HTTP client library itself. */
        PROGRAMMATIC
    }

    /**
     * Model of a partner interface as request or response of a client.
     *
     * @param model     the model
     * @param direction request ({@link Direction#INPUT}) or response ({@link Direction#OUTPUT})
     */
    public record ModelUse(TypeRef model, Direction direction) {

        /**
         * Validates the components.
         *
         * @param model     the model
         * @param direction direction
         */
        public ModelUse {
            Objects.requireNonNull(model, "model");
            Objects.requireNonNull(direction, "direction");
        }
    }

    /**
     * Repository used by an adapter.
     *
     * @param repository    the repository
     * @param managedEntity persistence type the repository manages, {@code null} if it manages none
     * @param usedEntities  further persistence types the repository refers to, e.g. in queries
     */
    public record RepositoryUse(TypeRef repository, TypeRef managedEntity, List<TypeRef> usedEntities)
            implements Collaborator {

        /**
         * Validates the components and copies the list.
         *
         * @param repository    the repository
         * @param managedEntity managed persistence type or {@code null}
         * @param usedEntities  used persistence types; {@code null} becomes empty
         */
        public RepositoryUse {
            Objects.requireNonNull(repository, "repository");
            usedEntities = usedEntities == null ? List.of() : List.copyOf(usedEntities);
        }
    }

    /**
     * Mapper used by an adapter.
     *
     * @param mapper the mapper
     */
    public record MapperUse(TypeRef mapper) implements Collaborator {

        /**
         * Validates the component.
         *
         * @param mapper the mapper
         */
        public MapperUse {
            Objects.requireNonNull(mapper, "mapper");
        }
    }
}
