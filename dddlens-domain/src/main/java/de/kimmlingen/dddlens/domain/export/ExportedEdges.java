package de.kimmlingen.dddlens.domain.export;

import java.util.List;
import java.util.Objects;

/**
 * Edges of the application in a model export: inbound and outbound adapters with their interfaces, persistence
 * types, foreign keys and mappings.
 *
 * @param inbound          inbound adapters
 * @param outbound         outbound adapters
 * @param persistenceTypes persistence types with their tables
 * @param foreignKeys      foreign keys of the schema
 * @param mappings         mappings of the mappers
 */
public record ExportedEdges(List<Inbound> inbound, List<Outbound> outbound,
        List<PersistenceType> persistenceTypes, List<ForeignKey> foreignKeys, List<Mapping> mappings) {

    /** Edges of an application without any. */
    public static final ExportedEdges EMPTY = new ExportedEdges(null, null, null, null, null);

    /**
     * Normalises the components.
     *
     * @param inbound          adapters; {@code null} becomes empty
     * @param outbound         adapters; {@code null} becomes empty
     * @param persistenceTypes types; {@code null} becomes empty
     * @param foreignKeys      keys; {@code null} becomes empty
     * @param mappings         mappings; {@code null} becomes empty
     */
    public ExportedEdges {
        inbound = inbound == null ? List.of() : List.copyOf(inbound);
        outbound = outbound == null ? List.of() : List.copyOf(outbound);
        persistenceTypes = persistenceTypes == null ? List.of() : List.copyOf(persistenceTypes);
        foreignKeys = foreignKeys == null ? List.of() : List.copyOf(foreignKeys);
        mappings = mappings == null ? List.of() : List.copyOf(mappings);
    }

    /**
     * Inbound adapter.
     *
     * @param type     qualified name of the adapter
     * @param apis     offered interfaces
     * @param services called use cases and application services
     */
    public record Inbound(String type, List<Interface> apis, List<String> services) {

        /**
         * Validates and normalises the components.
         *
         * @param type     not {@code null}
         * @param apis     interfaces; {@code null} becomes empty
         * @param services services; {@code null} becomes empty
         */
        public Inbound {
            Objects.requireNonNull(type, "type");
            apis = apis == null ? List.of() : List.copyOf(apis);
            services = services == null ? List.of() : List.copyOf(services);
        }
    }

    /**
     * Outbound adapter.
     *
     * @param type         qualified name of the adapter
     * @param ports        implemented ports
     * @param clients      used interfaces of partner systems
     * @param repositories used repositories
     */
    public record Outbound(String type, List<String> ports, List<Interface> clients,
            List<String> repositories) {

        /**
         * Validates and normalises the components.
         *
         * @param type         not {@code null}
         * @param ports        ports; {@code null} becomes empty
         * @param clients      clients; {@code null} becomes empty
         * @param repositories repositories; {@code null} becomes empty
         */
        public Outbound {
            Objects.requireNonNull(type, "type");
            ports = ports == null ? List.of() : List.copyOf(ports);
            clients = clients == null ? List.of() : List.copyOf(clients);
            repositories = repositories == null ? List.of() : List.copyOf(repositories);
        }
    }

    /**
     * Offered or used interface with its operations.
     *
     * @param type       qualified name of the interface
     * @param operations operations
     */
    public record Interface(String type, List<ExportedOperation> operations) {

        /**
         * Validates and normalises the components.
         *
         * @param type       not {@code null}
         * @param operations operations; {@code null} becomes empty
         */
        public Interface {
            Objects.requireNonNull(type, "type");
            operations = operations == null ? List.of() : List.copyOf(operations);
        }
    }

    /**
     * Persistence type.
     *
     * @param type  qualified name
     * @param table table; {@code null} if unknown
     */
    public record PersistenceType(String type, String table) {

        /**
         * Validates the components.
         *
         * @param type  not {@code null}
         * @param table table or {@code null}; blank becomes {@code null}
         */
        public PersistenceType {
            Objects.requireNonNull(type, "type");
            table = table == null || table.isBlank() ? null : table;
        }
    }

    /**
     * Foreign key of the schema.
     *
     * @param name              constraint name; {@code null} if unnamed
     * @param baseTable         table with the key columns
     * @param baseColumns       key columns
     * @param referencedTable   referenced table
     * @param referencedColumns referenced columns
     */
    public record ForeignKey(String name, String baseTable, String baseColumns, String referencedTable,
            String referencedColumns) {

        /**
         * Describes the key, e.g. {@code ORDER_LINE(ORDER_ID) -> ORDERS(ID)}.
         *
         * @return tables and columns, with the name in front if known
         */
        public String describe() {
            final String columns = baseTable + "(" + baseColumns + ") -> " + referencedTable + "(" + referencedColumns
                + ")";
            return name == null || name.isBlank() ? columns : name + ": " + columns;
        }
    }

    /**
     * Mapping of a mapper.
     *
     * @param mapper qualified name of the mapper
     * @param source type mapped from
     * @param target type mapped to
     */
    public record Mapping(String mapper, String source, String target) {
    }
}
