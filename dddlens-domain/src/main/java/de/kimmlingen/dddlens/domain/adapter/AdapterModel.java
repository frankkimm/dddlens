package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.UnaryOperator;

/**
 * What the architecture model knows about the edges of an application: inbound adapters with the interfaces they
 * offer, outbound adapters with the ports they implement and the partner systems they reach, persistence types with
 * their tables, and the mappers between the layers. The order of all lists is part of the model.
 *
 * @param analysedTypes all types of the analysed entries, to resolve names of the configuration
 * @param types         structure of every type another entry refers to, each type once
 * @param inbound       inbound adapters, sorted by name
 * @param outbound      outbound adapters, sorted by name
 * @param entities      persistence types
 * @param foreignKeys   foreign keys of the database schema, in order of their creation
 * @param mappers       mappers used by the adapters and the mappers they delegate to
 * @param clients       clients of partner systems outside the outbound adapters: declared clients that other
 *                      classes use and classes that call over HTTP themselves, sorted by client
 * @param sent          message channels the application sends to, sorted
 * @param database      how the application accesses its database, or {@code null} if it accesses none
 * @param unresolved    classes whose interface could not be recognised because a type of a framework was missing in
 *                      the sources, sorted
 * @param conflicts     elements two extensions describe differently, sorted
 * @param serializations own types methods of the application serialise, sorted
 * @param processCode   what the code does with business processes, e.g. who performs their steps
 * @param configuration keys of the configuration the code reads, sorted by key
 */
public record AdapterModel(SortedSet<TypeRef> analysedTypes, List<AdapterType> types, List<InboundAdapterInfo> inbound,
        List<OutboundAdapterInfo> outbound, List<PersistenceEntity> entities, List<ForeignKey> foreignKeys,
        List<MapperInfo> mappers, List<OutboundAdapterInfo.ClientUse> clients, List<MessageChannel> sent,
        DatabaseUse database, List<UnresolvedInterface> unresolved, List<FactConflict> conflicts,
        List<Serialization> serializations, de.kimmlingen.dddlens.domain.process.ProcessCode processCode,
        List<ConfigurationRead> configuration) {

    /**
     * Creates the model without serialisations.
     *
     * @param analysedTypes analysed types; {@code null} becomes empty
     * @param types         type structures; {@code null} becomes empty
     * @param inbound       inbound adapters; {@code null} becomes empty
     * @param outbound      outbound adapters; {@code null} becomes empty
     * @param entities      persistence types; {@code null} becomes empty
     * @param foreignKeys   foreign keys; {@code null} becomes empty
     * @param mappers       mappers; {@code null} becomes empty
     * @param clients       clients outside the outbound adapters; {@code null} becomes empty
     * @param sent          sent channels; {@code null} becomes empty
     * @param database      database access or {@code null}
     * @param unresolved    unresolved interfaces; {@code null} becomes empty
     * @param conflicts     differing descriptions; {@code null} becomes empty
     */
    public AdapterModel(final SortedSet<TypeRef> analysedTypes, final List<AdapterType> types,
            final List<InboundAdapterInfo> inbound, final List<OutboundAdapterInfo> outbound,
            final List<PersistenceEntity> entities, final List<ForeignKey> foreignKeys, final List<MapperInfo> mappers,
            final List<OutboundAdapterInfo.ClientUse> clients, final List<MessageChannel> sent,
            final DatabaseUse database, final List<UnresolvedInterface> unresolved,
            final List<FactConflict> conflicts) {
        this(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent, database,
            unresolved, conflicts, null);
    }

    /**
     * Returns this model with the own types its methods serialise.
     *
     * @param found the serialisations
     * @return the model
     */
    public AdapterModel withSerializations(final List<Serialization> found) {
        return new AdapterModel(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent,
            database, unresolved, conflicts, found, processCode, configuration);
    }

    /**
     * The own types a method serialises.
     *
     * @param type   the class
     * @param method name of the method
     * @return the types; empty if it serialises none
     */
    public List<TypeRef> serialized(final TypeRef type, final String method) {
        return serializations.stream().filter(found -> found.type().equals(type) && found.method().equals(method))
            .flatMap(found -> found.messages().stream()).distinct().toList();
    }

    /**
     * Creates the model without process code.
     *
     * @param analysedTypes  analysed types
     * @param types          type structures
     * @param inbound        inbound adapters
     * @param outbound       outbound adapters
     * @param entities       persistence types
     * @param foreignKeys    foreign keys
     * @param mappers        mappers
     * @param clients        clients outside the outbound adapters
     * @param sent           sent channels
     * @param database       database access or {@code null}
     * @param unresolved     unresolved interfaces
     * @param conflicts      differing descriptions
     * @param serializations serialisations
     */
    public AdapterModel(final SortedSet<TypeRef> analysedTypes, final List<AdapterType> types,
            final List<InboundAdapterInfo> inbound, final List<OutboundAdapterInfo> outbound,
            final List<PersistenceEntity> entities, final List<ForeignKey> foreignKeys, final List<MapperInfo> mappers,
            final List<OutboundAdapterInfo.ClientUse> clients, final List<MessageChannel> sent,
            final DatabaseUse database, final List<UnresolvedInterface> unresolved,
            final List<FactConflict> conflicts, final List<Serialization> serializations) {
        this(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent, database,
            unresolved, conflicts, serializations, null);
    }

    /**
     * Returns this model with what its code does with business processes.
     *
     * @param code the process code
     * @return the model
     */
    public AdapterModel withProcessCode(final de.kimmlingen.dddlens.domain.process.ProcessCode code) {
        return new AdapterModel(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent,
            database, unresolved, conflicts, serializations, code, configuration);
    }

    /**
     * Creates the model without the keys of the configuration the code reads.
     *
     * @param analysedTypes  analysed types
     * @param types          type structures
     * @param inbound        inbound adapters
     * @param outbound       outbound adapters
     * @param entities       persistence types
     * @param foreignKeys    foreign keys
     * @param mappers        mappers
     * @param clients        clients outside the outbound adapters
     * @param sent           sent channels
     * @param database       database access or {@code null}
     * @param unresolved     unresolved interfaces
     * @param conflicts      differing descriptions
     * @param serializations serialisations
     * @param processCode    process code
     */
    public AdapterModel(final SortedSet<TypeRef> analysedTypes, final List<AdapterType> types,
            final List<InboundAdapterInfo> inbound, final List<OutboundAdapterInfo> outbound,
            final List<PersistenceEntity> entities, final List<ForeignKey> foreignKeys, final List<MapperInfo> mappers,
            final List<OutboundAdapterInfo.ClientUse> clients, final List<MessageChannel> sent,
            final DatabaseUse database, final List<UnresolvedInterface> unresolved,
            final List<FactConflict> conflicts, final List<Serialization> serializations,
            final de.kimmlingen.dddlens.domain.process.ProcessCode processCode) {
        this(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent, database,
            unresolved, conflicts, serializations, processCode, null);
    }

    /**
     * Returns this model with the keys of the configuration its code reads.
     *
     * @param read the keys
     * @return the model
     */
    public AdapterModel withConfiguration(final List<ConfigurationRead> read) {
        return new AdapterModel(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent,
            database, unresolved, conflicts, serializations, processCode, read);
    }

    private static final AdapterModel EMPTY = new AdapterModel(null, null, null, null, null, null, null);

    /**
     * Creates a model without channels and database.
     *
     * @param analysedTypes analysed types; {@code null} becomes empty
     * @param types         type structures; {@code null} becomes empty
     * @param inbound       inbound adapters; {@code null} becomes empty
     * @param outbound      outbound adapters; {@code null} becomes empty
     * @param entities      persistence types; {@code null} becomes empty
     * @param foreignKeys   foreign keys; {@code null} becomes empty
     * @param mappers       mappers; {@code null} becomes empty
     */
    public AdapterModel(final SortedSet<TypeRef> analysedTypes, final List<AdapterType> types,
            final List<InboundAdapterInfo> inbound, final List<OutboundAdapterInfo> outbound,
            final List<PersistenceEntity> entities, final List<ForeignKey> foreignKeys, final List<MapperInfo> mappers) {
        this(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, null, null, null, null);
    }

    /**
     * Creates a model in which every interface could be recognised.
     *
     * @param analysedTypes analysed types; {@code null} becomes empty
     * @param types         type structures; {@code null} becomes empty
     * @param inbound       inbound adapters; {@code null} becomes empty
     * @param outbound      outbound adapters; {@code null} becomes empty
     * @param entities      persistence types; {@code null} becomes empty
     * @param foreignKeys   foreign keys; {@code null} becomes empty
     * @param mappers       mappers; {@code null} becomes empty
     * @param clients       clients outside the outbound adapters; {@code null} becomes empty
     * @param sent          sent channels; {@code null} becomes empty
     * @param database      database access or {@code null}
     */
    public AdapterModel(final SortedSet<TypeRef> analysedTypes, final List<AdapterType> types,
            final List<InboundAdapterInfo> inbound, final List<OutboundAdapterInfo> outbound,
            final List<PersistenceEntity> entities, final List<ForeignKey> foreignKeys, final List<MapperInfo> mappers,
            final List<OutboundAdapterInfo.ClientUse> clients, final List<MessageChannel> sent,
            final DatabaseUse database) {
        this(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent, database, null);
    }

    /**
     * Creates the model without differing descriptions of extensions.
     *
     * @param analysedTypes analysed types; {@code null} becomes empty
     * @param types         type structures; {@code null} becomes empty
     * @param inbound       inbound adapters; {@code null} becomes empty
     * @param outbound      outbound adapters; {@code null} becomes empty
     * @param entities      persistence types; {@code null} becomes empty
     * @param foreignKeys   foreign keys; {@code null} becomes empty
     * @param mappers       mappers; {@code null} becomes empty
     * @param clients       clients outside the outbound adapters; {@code null} becomes empty
     * @param sent          sent channels; {@code null} becomes empty
     * @param database      database access or {@code null}
     * @param unresolved    unresolved interfaces; {@code null} becomes empty
     */
    public AdapterModel(final SortedSet<TypeRef> analysedTypes, final List<AdapterType> types,
            final List<InboundAdapterInfo> inbound, final List<OutboundAdapterInfo> outbound,
            final List<PersistenceEntity> entities, final List<ForeignKey> foreignKeys, final List<MapperInfo> mappers,
            final List<OutboundAdapterInfo.ClientUse> clients, final List<MessageChannel> sent,
            final DatabaseUse database, final List<UnresolvedInterface> unresolved) {
        this(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent, database,
            unresolved, null);
    }

    /**
     * Copies the collections and rejects a type described twice.
     *
     * @param analysedTypes analysed types; {@code null} becomes empty
     * @param types         type structures; {@code null} becomes empty
     * @param inbound       inbound adapters; {@code null} becomes empty
     * @param outbound      outbound adapters; {@code null} becomes empty
     * @param entities      persistence types; {@code null} becomes empty
     * @param foreignKeys   foreign keys; {@code null} becomes empty
     * @param mappers       mappers; {@code null} becomes empty
     * @param clients       clients outside the outbound adapters; {@code null} becomes empty
     * @param sent          sent channels; {@code null} becomes empty
     * @param database      database access or {@code null}
     * @param unresolved    unresolved interfaces; {@code null} becomes empty
     * @param conflicts     differing descriptions; {@code null} becomes empty
     * @param serializations serialisations; {@code null} becomes empty
     * @param processCode   process code; {@code null} becomes {@link de.kimmlingen.dddlens.domain.process.ProcessCode#NONE}
     * @param configuration keys the code reads; {@code null} becomes empty
     */
    public AdapterModel {
        configuration = configuration == null ? List.of() : configuration.stream().sorted().toList();
        processCode = processCode == null ? de.kimmlingen.dddlens.domain.process.ProcessCode.NONE : processCode;
        serializations = serializations == null ? List.of() : serializations.stream().sorted().distinct().toList();
        unresolved = unresolved == null ? List.of() : unresolved.stream().sorted().distinct().toList();
        conflicts = conflicts == null ? List.of() : conflicts.stream().sorted().distinct().toList();
        clients = clients == null ? List.of()
            : clients.stream().sorted(java.util.Comparator.comparing(OutboundAdapterInfo.ClientUse::client)).toList();
        analysedTypes = Collections.unmodifiableSortedSet(
            analysedTypes == null ? new TreeSet<>() : new TreeSet<>(analysedTypes));
        types = types == null ? List.of() : List.copyOf(types);
        inbound = inbound == null ? List.of() : List.copyOf(inbound);
        outbound = outbound == null ? List.of() : List.copyOf(outbound);
        entities = entities == null ? List.of() : List.copyOf(entities);
        foreignKeys = foreignKeys == null ? List.of() : List.copyOf(foreignKeys);
        mappers = mappers == null ? List.of() : List.copyOf(mappers);
        sent = sent == null ? List.of() : sent.stream().sorted().toList();
        final long distinct = types.stream().map(AdapterType::type).distinct().count();
        if (distinct != types.size()) {
            throw new IllegalArgumentException("a type is described more than once");
        }
    }

    /**
     * Returns the model of an application without adapter information.
     *
     * @return the empty model
     */
    public static AdapterModel empty() {
        return EMPTY;
    }

    /**
     * Tells whether the model contains no adapter, persistence type, foreign key or mapper.
     *
     * @return {@code true} if there is nothing to show
     */
    public boolean isEmpty() {
        return inbound.isEmpty() && outbound.isEmpty() && entities.isEmpty() && foreignKeys.isEmpty()
            && mappers.isEmpty();
    }

    /**
     * Returns the structure of a type.
     *
     * @param type the type
     * @return the structure; empty if the type is not on the class path or no entry refers to it
     */
    public Optional<AdapterType> type(final TypeRef type) {
        return types.stream().filter(candidate -> candidate.type().equals(type)).findFirst();
    }

    /**
     * Returns a persistence type.
     *
     * @param type the type
     * @return the persistence type; empty if the type is none
     */
    public Optional<PersistenceEntity> entity(final TypeRef type) {
        return entities.stream().filter(candidate -> candidate.type().equals(type)).findFirst();
    }

    /**
     * Returns the persistence type foreign keys to a table lead to.
     *
     * @param table table name, lower case
     * @return the owner of the table; empty if no persistence type is mapped to it
     */
    public Optional<PersistenceEntity> tableOwner(final String table) {
        return entities.stream().filter(PersistenceEntity::tableOwner)
            .filter(candidate -> candidate.table().equals(table)).findFirst();
    }

    /**
     * Returns a mapper.
     *
     * @param mapper the mapper
     * @return the mapper; empty if it is unknown
     */
    public Optional<MapperInfo> mapper(final TypeRef mapper) {
        return mappers.stream().filter(candidate -> candidate.mapper().equals(mapper)).findFirst();
    }

    /**
     * Returns the structures by type, for repeated lookups.
     *
     * @return type structures in the order of the model
     */
    public Map<TypeRef, AdapterType> typesByRef() {
        final Map<TypeRef, AdapterType> result = new LinkedHashMap<>();
        types.forEach(type -> result.put(type.type(), type));
        return Collections.unmodifiableMap(result);
    }

    /**
     * Returns this model with the classes whose interface could not be recognised.
     *
     * @param classes the classes with the missing type
     * @return the model with them
     */
    public AdapterModel withUnresolved(final List<UnresolvedInterface> classes) {
        return new AdapterModel(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent,
            database, classes, conflicts, serializations, processCode, configuration);
    }

    /**
     * Returns this model with other inbound adapters.
     *
     * @param adapters the inbound adapters
     * @return the model with them
     */
    public AdapterModel withInbound(final List<InboundAdapterInfo> adapters) {
        return new AdapterModel(analysedTypes, types, adapters, outbound, entities, foreignKeys, mappers, clients,
            sent, database, unresolved, conflicts, serializations, processCode, configuration);
    }

    /**
     * Returns this model with the elements two extensions describe differently.
     *
     * @param differing the differing descriptions
     * @return the model with them
     */
    public AdapterModel withConflicts(final List<FactConflict> differing) {
        return new AdapterModel(analysedTypes, types, inbound, outbound, entities, foreignKeys, mappers, clients, sent,
            database, unresolved, differing, serializations, processCode, configuration);
    }

    /**
     * Returns this model with the foreign keys of the database schema.
     *
     * @param keys foreign keys in order of their creation
     * @return the model with the foreign keys
     */
    public AdapterModel withForeignKeys(final List<ForeignKey> keys) {
        return new AdapterModel(analysedTypes, types, inbound, outbound, entities, keys, mappers, clients, sent,
            database, unresolved, conflicts, serializations, processCode, configuration);
    }

    /**
     * All message channels of the application: those its inbound adapters receive from and those it sends to.
     *
     * @return the channels, sorted
     */
    public List<MessageChannel> channels() {
        return java.util.stream.Stream.concat(inbound.stream().flatMap(adapter -> adapter.received().stream()),
            sent.stream()).sorted().toList();
    }

    /**
     * Returns this model with every channel, received and sent, replaced, e.g. by the channel with the values of its
     * configuration key.
     *
     * @param change the replacement of a channel
     * @return the model with the replaced channels
     */
    public AdapterModel withChannels(final UnaryOperator<MessageChannel> change) {
        final List<InboundAdapterInfo> adapters = inbound.stream().map(adapter -> new InboundAdapterInfo(
            adapter.type(), adapter.apis(), adapter.services(), adapter.requestModels(), adapter.mappers(),
            adapter.typePath(), adapter.endpoints(), adapter.kind(), adapter.received().stream().map(change)
                .toList())).toList();
        return new AdapterModel(analysedTypes, types, adapters, outbound, entities, foreignKeys, mappers, clients,
            sent.stream().map(change).toList(), database, unresolved, conflicts, serializations, processCode,
            configuration);
    }
}
