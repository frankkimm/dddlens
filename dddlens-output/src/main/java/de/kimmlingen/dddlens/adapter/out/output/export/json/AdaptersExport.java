package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.Direction;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo.ServiceCall;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.MapperUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.RepositoryUse;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.CollectionTable;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EmbeddedKey;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityMember;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;

/**
 * Section {@code adapters} of the model export: inbound and outbound adapters, persistence and mappings. The
 * records define names and order of the fields of the format.
 *
 * @param inbound     inbound adapters
 * @param outbound    outbound adapters
 * @param persistence persistence types and foreign keys
 * @param mappings    mappings of all mappers
 * @param configuration keys of the configuration the application reads, from its code and from placeholders in its
 *                    configuration files; left out when there are none
 */
@JsonPropertyOrder({"inbound", "outbound", "persistence", "mappings", "configuration"})
record AdaptersExport(List<InboundExport> inbound, List<OutboundExport> outbound, PersistenceExport persistence,
        List<MappingExport> mappings,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ConfigurationExport> configuration) {

    /**
     * Creates the section from the adapters of the model.
     *
     * @param adapters the adapters
     * @return the section; {@code null} if there is nothing to export
     */
    static AdaptersExport of(final AdapterModel adapters) {
        if (adapters.isEmpty() && adapters.configuration().isEmpty()) {
            return null;
        }
        return new AdaptersExport(
            adapters.inbound().stream().map(adapter -> inbound(adapter, adapters)).toList(),
            adapters.outbound().stream().map(AdaptersExport::outbound).toList(),
            new PersistenceExport(adapters.entities().stream().map(AdaptersExport::entity).toList(),
                adapters.foreignKeys().stream().map(AdaptersExport::foreignKey).toList()),
            adapters.mappers().stream().flatMap(mapper -> mapper.mappings().stream()
                .map(mapping -> new MappingExport(name(mapper.mapper()), name(mapping.source()),
                    name(mapping.target())))).toList(),
            adapters.configuration().stream().map(read -> new ConfigurationExport(read.key(), read.codeDefault(),
                read.readers().stream().map(reader -> name(reader.type()) + "#" + reader.member()).toList()))
                .toList());
    }

    /**
     * A key of the configuration the application reads.
     *
     * @param key         the key
     * @param codeDefault the default the code names; left out without one
     * @param readers     the places in the code that read it, as {@code <class>#<member>}; empty for a key only a
     *                    placeholder in the configuration files names
     */
    @JsonPropertyOrder({"key", "codeDefault", "readers"})
    record ConfigurationExport(String key, @JsonInclude(JsonInclude.Include.NON_NULL) String codeDefault,
            List<String> readers) {
    }

    private static InboundExport inbound(final InboundAdapterInfo adapter, final AdapterModel adapters) {
        return new InboundExport(name(adapter.type()),
            adapter.apis().stream().map(api -> new ApiExport(name(api),
                operations(adapter.served(adapters.type(api).map(AdapterType::operations).orElse(List.of())))))
                .toList(),
            adapter.services().stream().map(ServiceCall::service).map(AdaptersExport::name).toList(),
            names(adapter.requestModels()), names(adapter.mappers()));
    }

    private static OutboundExport outbound(final OutboundAdapterInfo adapter) {
        return new OutboundExport(name(adapter.type()), names(adapter.ports()),
            adapter.collaborators().stream().filter(ClientUse.class::isInstance).map(ClientUse.class::cast)
                .map(client -> new ClientExport(name(client.client()), operations(client.operations()),
                    models(client, Direction.INPUT), models(client, Direction.OUTPUT))).toList(),
            adapter.collaborators().stream().filter(RepositoryUse.class::isInstance).map(RepositoryUse.class::cast)
                .map(repository -> new RepositoryExport(name(repository.repository()),
                    name(repository.managedEntity()), names(repository.usedEntities()))).toList(),
            adapter.collaborators().stream().filter(MapperUse.class::isInstance).map(MapperUse.class::cast)
                .map(mapper -> name(mapper.mapper())).toList(),
            names(adapter.entities()));
    }

    private static List<String> models(final ClientUse client, final Direction direction) {
        return client.models().stream().filter(model -> model.direction() == direction)
            .map(model -> name(model.model())).toList();
    }

    private static EntityExport entity(final PersistenceEntity entity) {
        return new EntityExport(name(entity.type()), entity.table(),
            entity.members().stream().map(AdaptersExport::member).toList(),
            entity.parts().stream().filter(EmbeddedKey.class::isInstance).map(EmbeddedKey.class::cast)
                .map(key -> new EmbeddedKeyExport(name(key.type()), key.field(),
                    key.columns().stream().map(AdaptersExport::member).toList())).toList(),
            entity.parts().stream().filter(CollectionTable.class::isInstance).map(CollectionTable.class::cast)
                .map(table -> new CollectionTableExport(table.table(), table.field(), table.joinColumn(),
                    table.elementColumn(), table.elementType())).toList());
    }

    private static MemberExport member(final EntityMember member) {
        return new MemberExport(member.name(), member.type(), member.kind().name(), member.column());
    }

    private static ForeignKeyExport foreignKey(final ForeignKey key) {
        return new ForeignKeyExport(key.name(), key.baseTable(), key.baseColumns(), key.referencedTable(),
            key.referencedColumns());
    }

    private static List<OperationExport> operations(final List<Operation> operations) {
        return operations.stream().map(operation -> new OperationExport(operation.name(), operation.returnType(),
            operation.parameters().stream()
                .map(parameter -> new ParameterExport(parameter.name(), parameter.type())).toList(),
            operation.endpoint().map(endpoint -> new HttpExport(endpoint.method(), endpoint.path())).orElse(null)))
            .toList();
    }

    private static List<String> names(final List<TypeRef> types) {
        return types.stream().map(AdaptersExport::name).toList();
    }

    private static String name(final TypeRef type) {
        return type == null ? null : type.qualifiedName();
    }

    /**
     * Inbound adapter.
     *
     * @param type          the adapter
     * @param apis          offered interfaces
     * @param services      called use cases and application services
     * @param requestModels API models in the parameters of the adapter
     * @param mappers       used mappers
     */
    @JsonPropertyOrder({"type", "apis", "services", "requestModels", "mappers"})
    record InboundExport(String type, List<ApiExport> apis, List<String> services, List<String> requestModels,
            List<String> mappers) {
    }

    /**
     * Offered interface.
     *
     * @param type       the interface
     * @param operations its operations; empty if the interface is not on the class path
     */
    @JsonPropertyOrder({"type", "operations"})
    record ApiExport(String type, List<OperationExport> operations) {
    }

    /**
     * Operation as declared.
     *
     * @param name       method name
     * @param returnType declared return type in short form
     * @param parameters parameters
     * @param http       HTTP method and path; omitted if the operation declares none
     */
    @JsonPropertyOrder({"name", "returnType", "parameters", "http"})
    record OperationExport(String name, String returnType, List<ParameterExport> parameters,
            @JsonInclude(JsonInclude.Include.NON_NULL) HttpExport http) {
    }

    /**
     * HTTP method and path of an operation.
     *
     * @param method HTTP method in upper case
     * @param path   path of type and method, as declared; for an offered interface the path of the serving adapter
     *               class, if it declares one
     */
    @JsonPropertyOrder({"method", "path"})
    record HttpExport(String method, String path) {
    }

    /**
     * Parameter of an operation.
     *
     * @param name parameter name, {@code null} if unknown
     * @param type declared type in short form
     */
    @JsonPropertyOrder({"name", "type"})
    record ParameterExport(String name, String type) {
    }

    /**
     * Outbound adapter.
     *
     * @param type         the adapter
     * @param ports        implemented ports
     * @param clients      used clients of partner systems
     * @param repositories used repositories
     * @param mappers      used mappers
     * @param entities     persistence types the adapter itself refers to
     */
    @JsonPropertyOrder({"type", "ports", "clients", "repositories", "mappers", "entities"})
    record OutboundExport(String type, List<String> ports, List<ClientExport> clients,
            List<RepositoryExport> repositories, List<String> mappers, List<String> entities) {
    }

    /**
     * Client of a partner system.
     *
     * @param type           the client
     * @param operations     operations of the partner interface
     * @param requestModels  models passed to the partner
     * @param responseModels models returned by the partner
     */
    @JsonPropertyOrder({"type", "operations", "requestModels", "responseModels"})
    record ClientExport(String type, List<OperationExport> operations, List<String> requestModels,
            List<String> responseModels) {
    }

    /**
     * Repository.
     *
     * @param type    the repository
     * @param manages persistence type it manages, may be {@code null}
     * @param uses    further persistence types it refers to
     */
    @JsonPropertyOrder({"type", "manages", "uses"})
    record RepositoryExport(String type, String manages, List<String> uses) {
    }

    /**
     * Persistence of the application.
     *
     * @param entities    persistence types
     * @param foreignKeys foreign keys of the schema
     */
    @JsonPropertyOrder({"entities", "foreignKeys"})
    record PersistenceExport(List<EntityExport> entities, List<ForeignKeyExport> foreignKeys) {
    }

    /**
     * Persistence type.
     *
     * @param type             the type
     * @param table            table name
     * @param members          persistent fields
     * @param embeddedKeys     composite keys
     * @param collectionTables tables of collection fields
     */
    @JsonPropertyOrder({"type", "table", "members", "embeddedKeys", "collectionTables"})
    record EntityExport(String type, String table, List<MemberExport> members, List<EmbeddedKeyExport> embeddedKeys,
            List<CollectionTableExport> collectionTables) {
    }

    /**
     * Persistent field.
     *
     * @param name   field name
     * @param type   declared type in short form
     * @param kind   kind of field
     * @param column column or collection table, may be {@code null}
     */
    @JsonPropertyOrder({"name", "type", "kind", "column"})
    record MemberExport(String name, String type, String kind, String column) {
    }

    /**
     * Composite key.
     *
     * @param type    key type
     * @param field   field holding the key
     * @param columns fields of the key
     */
    @JsonPropertyOrder({"type", "field", "columns"})
    record EmbeddedKeyExport(String type, String field, List<MemberExport> columns) {
    }

    /**
     * Table of a collection field.
     *
     * @param table         table name
     * @param field         field
     * @param joinColumn    column referring to the owning row, may be {@code null}
     * @param elementColumn column of the value
     * @param elementType   type of the value
     */
    @JsonPropertyOrder({"table", "field", "joinColumn", "elementColumn", "elementType"})
    record CollectionTableExport(String table, String field, String joinColumn, String elementColumn,
            String elementType) {
    }

    /**
     * Foreign key.
     *
     * @param name              constraint name, may be {@code null}
     * @param baseTable         table with the foreign key columns
     * @param baseColumns       foreign key columns
     * @param referencedTable   referenced table
     * @param referencedColumns referenced columns
     */
    @JsonPropertyOrder({"name", "baseTable", "baseColumns", "referencedTable", "referencedColumns"})
    record ForeignKeyExport(String name, String baseTable, String baseColumns, String referencedTable,
            String referencedColumns) {
    }

    /**
     * Mapping of a mapper.
     *
     * @param mapper the mapper
     * @param source type mapped from
     * @param target type mapped to
     */
    @JsonPropertyOrder({"mapper", "source", "target"})
    record MappingExport(String mapper, String source, String target) {
    }
}
