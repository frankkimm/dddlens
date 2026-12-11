package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.adaptermodel.model.AdapterCode;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterCodePort;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.usecase.AccessKind;
import de.kimmlingen.dddlens.domain.usecase.AccessOverride;
import de.kimmlingen.dddlens.domain.usecase.AccessOverrideService;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
import de.kimmlingen.dddlens.domain.usecase.EndpointKind;
import de.kimmlingen.dddlens.domain.usecase.RimFacts;
import de.kimmlingen.dddlens.domain.usecase.UseCaseKinds;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import de.kimmlingen.dddlens.domain.usecase.UseCaseViewService;
import de.kimmlingen.dddlens.domain.usecase.UseCaseViewSettings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Computes the views of the use cases of a run: gathers the facts of the rims of the application from its adapter
 * model and the code of its adapters, resolves the settings and lets the domain compute the views.
 */
public class UseCaseViewsService {

    private static final String JPA_REPOSITORY = "JpaRepository";

    private static final String REST_CLIENT = "RestClient";

    private static final String ENTITY_MANAGER = "EntityManager";

    private final AdapterCodePort adapterCodePort;

    private final UseCaseViewService views = new UseCaseViewService();
    private final TechnologyHints hints;

    /**
     * Creates the service.
     *
     * @param adapterCodePort access to the code of the adapters; {@code null} without such access, then the views
     *                        follow the adapters only by their types
     */
    public UseCaseViewsService(final AdapterCodePort adapterCodePort) {
        this(adapterCodePort, TechnologyHints.NONE);
    }

    /**
     * Creates the service with the persistence libraries the technologies of the run name.
     *
     * @param adapterCodePort access to the code of the adapters; {@code null} without such access
     * @param hints           what the technologies of the run name
     */
    public UseCaseViewsService(final AdapterCodePort adapterCodePort, final TechnologyHints hints) {
        this.hints = hints == null ? TechnologyHints.NONE : hints;
        this.adapterCodePort = adapterCodePort;
    }

    /**
     * Computes the views of the use cases.
     *
     * @param model       the architecture model with its adapter model
     * @param environment configuration and input of the run
     * @return the views; empty if they are switched off
     */
    public List<UseCaseView> views(final ArchitectureModel model, final RenderingEnvironment environment) {
        return viewsWithFindings(model, environment).views();
    }

    /**
     * The views of the use cases with the findings of access settings that took no effect.
     *
     * @param views    the views
     * @param findings findings of the access settings
     * @param kinds    whether the use cases read, as decided from what they reach
     */
    public record Views(List<UseCaseView> views, List<Finding> findings, UseCaseKinds kinds) {

        /**
         * Copies the lists.
         *
         * @param views    views; required
         * @param findings findings; required
         * @param kinds    kinds; {@code null} becomes none
         */
        public Views {
            views = List.copyOf(views);
            findings = List.copyOf(findings);
            kinds = kinds == null ? UseCaseKinds.none() : kinds;
        }

        /**
         * Creates views without decided kinds.
         *
         * @param views    views; required
         * @param findings findings; required
         */
        public Views(final List<UseCaseView> views, final List<Finding> findings) {
            this(views, findings, null);
        }
    }

    /**
     * Computes the views of the use cases, with the access of port methods to tables set in the configuration taking
     * precedence over the access derived from method names.
     *
     * @param model       the architecture model with its adapter model
     * @param environment configuration and input of the run
     * @return the views and the findings of access settings that took no effect; empty if the views are switched off
     */
    public Views viewsWithFindings(final ArchitectureModel model, final RenderingEnvironment environment) {
        final DddlensConfiguration configuration = environment.configuration();
        final UseCaseViewSettings settings = settings(configuration, model);
        if (!settings.enabled()) {
            return new Views(List.of(), List.of());
        }
        final List<TypeRef> extra = configuration.diagrams().sequenceEntryPoints().stream()
            .map(name -> configuration.resolveType(name, model.types().keySet())).toList();
        // The code is read for the adapters and for implementations of repositories in the model.
        if (adapterCodePort == null) {
            return withAccess(model, configuration, rims(model, null), extra, settings);
        }
        try (AdapterCode code = adapterCodePort.open(environment)) {
            return withAccess(model, configuration, rims(model, code), extra, settings);
        }
    }

    /**
     * The port methods of a use case with the work of their adapters as derived from the code, before the settings of
     * the configuration.
     *
     * @param reached   the steps the use case reaches
     * @param all       the steps of all port methods of the application
     * @param overrides the access settings of the configuration, resolved against the model
     */
    public record PortMethods(List<RimFacts.PortStep> reached, List<RimFacts.PortStep> all,
            List<AccessOverride> overrides) {

        /**
         * Copies the lists.
         *
         * @param reached   steps; required
         * @param all       steps; required
         * @param overrides settings; required
         */
        public PortMethods {
            reached = List.copyOf(reached);
            all = List.copyOf(all);
            overrides = List.copyOf(overrides);
        }
    }

    /**
     * Follows one use case as for its view and returns the port methods it reaches, for setting their access.
     *
     * @param model       the architecture model with its adapter model
     * @param environment configuration and input of the application
     * @param entry       the entry of the use case
     * @return the steps without the settings, and the settings
     */
    public PortMethods portMethods(final ArchitectureModel model, final RenderingEnvironment environment,
            final TypeRef entry) {
        final DddlensConfiguration configuration = environment.configuration();
        final RimFacts rims;
        if (adapterCodePort == null) {
            rims = rims(model, null);
        } else {
            try (AdapterCode code = adapterCodePort.open(environment)) {
                rims = rims(model, code);
            }
        }
        return new PortMethods(views.reachedSteps(model, rims, entry), rims.portSteps(),
            overrides(model, configuration));
    }

    private static List<AccessOverride> overrides(final ArchitectureModel model,
            final DddlensConfiguration configuration) {
        return configuration.diagrams().useCases().access().stream()
            .map(entry -> new AccessOverride(entry.method(), configuration.resolveType(entry.type(),
                model.types().keySet()), entry.methodName(), entry.access(), entry.tables()))
            .toList();
    }

    private Views withAccess(final ArchitectureModel model, final DddlensConfiguration configuration,
            final RimFacts rims, final List<TypeRef> extra, final UseCaseViewSettings settings) {
        final List<AccessOverride> overrides = overrides(model, configuration);
        final AccessOverrideService.Applied applied = new AccessOverrideService().apply(rims.portSteps(), overrides);
        final RimFacts adjusted = new RimFacts(rims.callers(), applied.steps(), rims.receivers());
        final UseCaseViewService.Result result = views.viewsAndKinds(model, adjusted, extra, settings);
        return new Views(result.views(), applied.findings(), result.kinds());
    }

    /**
     * Returns the settings of the views with the entries resolved against the model.
     *
     * @param configuration the configuration
     * @param model         the model
     * @return the settings
     */
    static UseCaseViewSettings settings(final DddlensConfiguration configuration, final ArchitectureModel model) {
        final DddlensConfiguration.UseCasesConfig config = configuration.diagrams().useCases();
        return new UseCaseViewSettings(config.enabled(), config.select(), resolve(config.include(), configuration,
            model), resolve(config.exclude(), configuration, model), config.maxParticipantsPerLayer());
    }

    private static TreeSet<TypeRef> resolve(final List<String> names, final DddlensConfiguration configuration,
            final ArchitectureModel model) {
        return names.stream().map(name -> configuration.resolveType(name, model.types().keySet()))
            .collect(Collectors.toCollection(TreeSet::new));
    }

    /**
     * Gathers the facts of the rims: callers with their operations, the work of the outbound adapters per port
     * method and the receivers of messages.
     */
    private RimFacts rims(final ArchitectureModel model, final AdapterCode code) {
        final AdapterModel adapters = model.adapters() == null ? AdapterModel.empty() : model.adapters();
        final List<RimFacts.Caller> callers = new ArrayList<>();
        final List<RimFacts.Receiver> receivers = new ArrayList<>();
        for (final InboundAdapterInfo inbound : adapters.inbound()) {
            callers.addAll(callers(inbound, adapters, model, code));
            receiver(inbound, model, code).ifPresent(receivers::add);
        }
        return new RimFacts(callers, portSteps(model, adapters, code), receivers);
    }

    private static List<RimFacts.Caller> callers(final InboundAdapterInfo inbound, final AdapterModel adapters,
            final ArchitectureModel model, final AdapterCode code) {
        final Map<TypeRef, Set<String>> operations = new LinkedHashMap<>();
        inbound.services().forEach(service -> operations.put(service.service(), new TreeSet<>()));
        if (code != null) {
            final List<Operation> all = new ArrayList<>(inbound.endpoints());
            for (final TypeRef api : inbound.apis()) {
                adapters.type(api).map(AdapterType::operations).ifPresent(all::addAll);
            }
            for (final Operation operation : all) {
                for (final AdapterCode.Call call : code.calls(inbound.type(), operation.name(),
                        operation.parameters().size())) {
                    final Set<String> names = operations.get(call.owner());
                    if (names != null) {
                        names.add(operation.name());
                    }
                }
            }
        }
        return operations.entrySet().stream().filter(entry -> model.types().containsKey(entry.getKey()))
            .map(entry -> new RimFacts.Caller(inbound.type(), entry.getKey(), List.copyOf(entry.getValue())))
            .toList();
    }

    private static Optional<RimFacts.Receiver> receiver(final InboundAdapterInfo inbound,
            final ArchitectureModel model, final AdapterCode code) {
        final List<MessageChannel> received = inbound.received();
        if (received.isEmpty()) {
            return Optional.empty();
        }
        final Set<CallSite> calls = new LinkedHashSet<>();
        if (code != null) {
            for (final String method : received.stream().map(MessageChannel::method).distinct().toList()) {
                code.calls(inbound.type(), method, -1).stream()
                    .filter(call -> model.types().containsKey(call.owner()))
                    .forEach(call -> calls.add(new CallSite(call.owner(), call.method())));
            }
        }
        final String channels = received.stream().filter(MessageChannel::named).map(MessageChannel::name)
            .distinct().sorted().collect(Collectors.joining(", "));
        return Optional.of(new RimFacts.Receiver(inbound.type(), channels.isEmpty() ? null : channels,
            List.copyOf(calls)));
    }

    /**
     * The work of the outbound adapters for every method of the ports they implement.
     */
    private List<RimFacts.PortStep> portSteps(final ArchitectureModel model, final AdapterModel adapters,
            final AdapterCode code) {
        final List<RimFacts.PortStep> steps = new ArrayList<>();
        for (final OutboundAdapterInfo outbound : adapters.outbound()) {
            for (final TypeRef port : outbound.ports()) {
                final TypeInfo info = model.types().get(port);
                if (info == null || info.kind() != TypeKind.INTERFACE) {
                    continue;
                }
                for (final MethodInfo method : info.methods()) {
                    steps.add(step(port, method, outbound, adapters, code));
                }
            }
        }
        steps.addAll(repositorySteps(model, adapters, code));
        return steps;
    }

    /**
     * The work of implementations of repositories in the model that are no recognised outbound adapter, e.g. when no
     * package of outbound adapters is configured: a method calling a persistence interface (JPA, Hibernate, Spring
     * Data, JDBC) reaches the tables of the entity of the aggregate of the repository, or the database when they are
     * not known.
     */
    private List<RimFacts.PortStep> repositorySteps(final ArchitectureModel model,
            final AdapterModel adapters, final AdapterCode code) {
        final List<RimFacts.PortStep> steps = new ArrayList<>();
        if (code == null) {
            return steps;
        }
        final Set<TypeRef> known = new LinkedHashSet<>();
        adapters.outbound().forEach(outbound -> known.add(outbound.type()));
        for (final TypeInfo implementation : model.types().values()) {
            if (known.contains(implementation.type())) {
                continue;
            }
            // A repository interface extending a persistence interface, e.g. of Spring Data, is implemented by the
            // framework: all its methods reach the database.
            final Optional<String> declared = implementation.kind() == TypeKind.INTERFACE
                ? implementation.supertypes().stream().map(this::persistenceTechnology)
                    .flatMap(Optional::stream).findFirst()
                : Optional.empty();
            if (implementation.kind() != TypeKind.CLASS && declared.isEmpty()) {
                continue;
            }
            for (final TypeRef port : implementation.supertypes()) {
                final TypeInfo info = model.types().get(port);
                final TypeRef aggregate = model.rolesOf(port).dddRole()
                    .filter(role -> role.role() == Role.REPOSITORY).map(role -> role.details().aggregate())
                    .orElse(null);
                if (info == null || info.kind() != TypeKind.INTERFACE || aggregate == null) {
                    continue;
                }
                for (final MethodInfo method : info.methods()) {
                    final Optional<String> technology = declared.isPresent() ? declared
                        : code.calls(implementation.type(), method.name(), method.parameterTypes().size()).stream()
                            .map(call -> persistenceTechnology(call.owner()))
                            .flatMap(Optional::stream)
                            .findFirst();
                    if (technology.isEmpty()) {
                        continue;
                    }
                    final AccessKind access = UseCaseViewService.writing(method.name()) ? AccessKind.WRITE
                        : AccessKind.READ;
                    final List<String> tables = tablesOf(Set.of(aggregate), adapters);
                    final List<Endpoint> endpoints = tables.isEmpty()
                        ? List.of(new Endpoint(EndpointKind.DATABASE, technology.get(), null, access))
                        : tables.stream().map(table -> new Endpoint(EndpointKind.TABLE, table, null, access))
                            .toList();
                    steps.add(new RimFacts.PortStep(port, method.name(), implementation.type(), List.of(),
                        endpoints));
                }
            }
        }
        return steps;
    }

    /**
     * The persistence technology of a called type, by its package; empty for other types.
     */
    private Optional<String> persistenceTechnology(final TypeRef owner) {
        return Optional.ofNullable(hints.persistenceLibrary(owner.qualifiedName()));
    }

    private static RimFacts.PortStep step(final TypeRef port, final MethodInfo method,
            final OutboundAdapterInfo outbound, final AdapterModel adapters, final AdapterCode code) {
        final Set<TypeRef> persistence = new LinkedHashSet<>();
        final List<Endpoint> endpoints = new ArrayList<>();
        final AccessKind access = UseCaseViewService.writing(method.name()) ? AccessKind.WRITE : AccessKind.READ;
        AccessKind calls = AccessKind.UNKNOWN;
        if (code != null) {
            for (final AdapterCode.Step step : code.steps(outbound.type(), method.name(),
                    method.parameterTypes().size())) {
                final TypeRef participant = TypeRef.of(step.participant());
                final AccessKind stepAccess = UseCaseViewService.access(step.method(), method.name());
                switch (step.stereotype()) {
                    case JPA_REPOSITORY -> {
                        persistence.add(participant);
                        // Without a known managed entity (e.g. a Spring Data repository) the tables of the entities
                        // the adapter works with count.
                        final List<String> tables = tables(outbound, participant, adapters);
                        (tables.isEmpty() ? entityTables(outbound, adapters) : tables).forEach(table ->
                            endpoints.add(new Endpoint(EndpointKind.TABLE, table, null, stepAccess)));
                    }
                    case REST_CLIENT -> {
                        endpoints.add(client(outbound, participant));
                        calls = UseCaseKinds.stronger(calls, http(outbound, participant, step.method()));
                    }
                    default -> {
                        if (ENTITY_MANAGER.equals(step.name())) {
                            entityTables(outbound, adapters).forEach(table -> endpoints.add(
                                new Endpoint(EndpointKind.TABLE, table, null, stepAccess)));
                        } else if (clientOf(outbound, participant).isPresent()) {
                            endpoints.add(client(outbound, participant));
                            calls = UseCaseKinds.stronger(calls, http(outbound, participant, step.method()));
                        }
                    }
                }
            }
            for (final AdapterCode.Call call : code.calls(outbound.type(), method.name(),
                    method.parameterTypes().size())) {
                if (clientOf(outbound, call.owner()).isPresent()) {
                    endpoints.add(client(outbound, call.owner()));
                    calls = UseCaseKinds.stronger(calls, http(outbound, call.owner(), call.method()));
                }
                // A channel sent by a helper of the adapter, e.g. a publisher, counts as sent by the adapter.
                sent(adapters, call.owner(), call.method(), access).forEach(endpoints::add);
            }
            // A channel sent in a private helper of the adapter counts as sent by the method of the port.
            for (final AdapterCode.Call own : code.ownMethods(outbound.type(), method.name(),
                    method.parameterTypes().size())) {
                sent(adapters, own.owner(), own.method(), access).forEach(endpoints::add);
            }
        }
        sent(adapters, outbound.type(), method.name(), access).forEach(endpoints::add);
        return new RimFacts.PortStep(port, method.name(), outbound.type(), List.copyOf(persistence),
            endpoints.stream().distinct().toList(), calls);
    }

    /**
     * What a call of a client does by the HTTP method of the called operation; unknown without one.
     */
    private static AccessKind http(final OutboundAdapterInfo outbound, final TypeRef client, final String method) {
        return clientOf(outbound, client).stream()
            .flatMap(use -> use.operations().stream())
            .filter(operation -> operation.name().equals(method) && operation.http() != null)
            .map(operation -> UseCaseKinds.ofHttpMethod(operation.http().method()))
            .reduce(AccessKind.UNKNOWN, UseCaseKinds::stronger);
    }

    private static List<Endpoint> sent(final AdapterModel adapters, final TypeRef type, final String method,
            final AccessKind access) {
        return adapters.sent().stream()
            .filter(channel -> channel.type().equals(type) && method.equals(channel.method()))
            .map(channel -> new Endpoint(EndpointKind.CHANNEL, channel.named() ? channel.name() : channel.location(),
                channelDetail(channel), access))
            .toList();
    }

    /**
     * The detail of a channel: its technology and, as far as the code shows them, the simple names of the types of
     * its messages, e.g. {@code jms: OrderPlaced}.
     */
    private static String channelDetail(final de.kimmlingen.dddlens.domain.adapter.MessageChannel channel) {
        return channel.messageTypes().isEmpty() ? channel.technology().label() : channel.technology().label()
            + ": " + String.join(", ", channel.messageTypes().stream().map(TypeRef::simpleName).toList());
    }

    private static Optional<OutboundAdapterInfo.ClientUse> clientOf(final OutboundAdapterInfo outbound,
            final TypeRef type) {
        return outbound.collaborators().stream()
            .filter(OutboundAdapterInfo.ClientUse.class::isInstance)
            .map(OutboundAdapterInfo.ClientUse.class::cast)
            .filter(client -> client.client().equals(type))
            .findFirst();
    }

    private static Endpoint client(final OutboundAdapterInfo outbound, final TypeRef type) {
        final Optional<OutboundAdapterInfo.ClientUse> use = clientOf(outbound, type);
        final String detail = use.map(client -> client.target() != null ? client.target() : client.name())
            .orElse(null);
        return new Endpoint(EndpointKind.EXTERNAL_SYSTEM, type.simpleName(), detail, AccessKind.UNKNOWN);
    }

    /**
     * Tables a repository of the adapter reaches: those of the entity it manages and of the entities it uses, with
     * their collection tables.
     */
    private static List<String> tables(final OutboundAdapterInfo outbound, final TypeRef repository,
            final AdapterModel adapters) {
        final Set<TypeRef> entities = new LinkedHashSet<>();
        outbound.collaborators().stream()
            .filter(OutboundAdapterInfo.RepositoryUse.class::isInstance)
            .map(OutboundAdapterInfo.RepositoryUse.class::cast)
            .filter(use -> use.repository().equals(repository))
            .forEach(use -> {
                if (use.managedEntity() != null) {
                    entities.add(use.managedEntity());
                }
                entities.addAll(use.usedEntities());
            });
        return tablesOf(entities, adapters);
    }

    private static List<String> entityTables(final OutboundAdapterInfo outbound, final AdapterModel adapters) {
        return tablesOf(new LinkedHashSet<>(outbound.entities()), adapters);
    }

    private static List<String> tablesOf(final Set<TypeRef> entities, final AdapterModel adapters) {
        final Set<String> tables = new TreeSet<>();
        for (final TypeRef entity : entities) {
            adapters.entity(entity).ifPresent(found -> {
                if (found.table() != null) {
                    tables.add(found.table());
                }
                found.parts().stream().filter(PersistenceEntity.CollectionTable.class::isInstance)
                    .map(PersistenceEntity.CollectionTable.class::cast)
                    .forEach(collection -> tables.add(collection.table()));
            });
        }
        return List.copyOf(tables);
    }
}
