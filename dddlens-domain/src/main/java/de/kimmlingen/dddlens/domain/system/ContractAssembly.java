package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiPaths;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.SpecificationOwners;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Makes the specifications of HTTP operations contracts of the system. A specification named in several places, under
 * {@code apis}, under {@code consumesApis}, in the catalogue or for a frontend, is one contract: the same source or the
 * same name. Its providers are the applications that name it under {@code apis} or provide it in the catalogue, or,
 * when none is named, the analysed applications whose endpoints carry out the most of its operations, at least half
 * of them. Its users are the clients whose
 * derived relations reach operations of a provider, the steps of processes whose performers reach such a client, the
 * frontends whose calls reach its operations, and the applications that name it under {@code consumesApis}; for them
 * a client is searched among the relations and, without one, among the operations of their clients directly.
 */
public final class ContractAssembly {

    /**
     * Adds the contracts and the findings about them to a system.
     *
     * @param system    the system with its participants, relations, process map and frontends
     * @param workspace the workspace, for the path prefixes of the applications
     * @param sources   the specifications read for the contracts
     * @return the system with its contracts; the same system without any specification of HTTP operations
     */
    public SystemModel apply(final SystemModel system, final Workspace workspace, final ContractSources sources) {
        Objects.requireNonNull(system, "system");
        Objects.requireNonNull(workspace, "workspace");
        final ContractSources given = sources == null ? ContractSources.NONE : sources;
        final List<SystemFinding> findings = new ArrayList<>();
        // what reading a description found is reported once: the assembly of the channels may have reported it for
        // the descriptions it was given, and the catalogue may name a description of the workspace again
        final Set<String> reported = new LinkedHashSet<>();
        system.findings().stream().filter(finding -> finding.category() == Category.CONTRACT_PROBLEM)
            .forEach(finding -> reported.add(normalised(finding.subject()) + "|" + finding.message()));
        given.consumed().forEach((application, specifications) -> specifications.forEach(specification ->
            specification.findings().forEach(finding -> {
                if (reported.add(normalised(specification.source()) + "|" + finding.message())) {
                    findings.add(SystemFinding.of(Category.CONTRACT_PROBLEM, application, specification.source(),
                        finding.message()));
                }
            })));
        given.provided().values().forEach(specifications -> specifications.forEach(specification -> specification
            .findings().forEach(finding -> reported.add(normalised(specification.source()) + "|"
                + finding.message()))));
        given.catalog().forEach(entry -> entry.specification().findings().forEach(finding -> {
            if (reported.add(normalised(entry.specification().source()) + "|" + finding.message())) {
                findings.add(SystemFinding.of(Category.CONTRACT_PROBLEM, "", entry.entity(), finding.message()));
            }
        }));
        final List<Bucket> buckets = buckets(system, given);
        if (buckets.isEmpty() && findings.isEmpty()) {
            return system;
        }
        final Map<String, ApplicationParticipant> applications = new LinkedHashMap<>();
        system.participants().stream().filter(ApplicationParticipant.class::isInstance)
            .map(ApplicationParticipant.class::cast).forEach(application -> applications.put(application.name(),
                application));
        final Set<String> frontendNames = system.frontends().stream().map(AnalysedFrontend::name)
            .collect(Collectors.toSet());
        final Function<String, String> prefixes = name -> workspace.applications().stream()
            .filter(application -> application.name().equals(name)).map(Application::pathPrefix)
            .filter(Objects::nonNull).findFirst().orElse(null);
        final List<ApiContract> contracts = new ArrayList<>();
        final Map<String, List<Bucket>> provided = new LinkedHashMap<>();
        final Map<Bucket, List<ContractProvider>> providersOf = new LinkedHashMap<>();
        for (final Bucket bucket : buckets) {
            final List<ContractProvider> providers = providers(bucket, applications, frontendNames, prefixes,
                findings);
            providersOf.put(bucket, providers);
            providers.forEach(provider -> provided.computeIfAbsent(provider.application(), key -> new ArrayList<>())
                .add(bucket));
        }
        final Map<String, List<ContractDeviation>> endpointsWithout = endpointsWithoutContract(provided, providersOf,
            applications, findings);
        for (final Bucket bucket : buckets) {
            final List<ContractProvider> providers = providersOf.get(bucket);
            final List<ContractDeviation> deviations = new ArrayList<>();
            providers.forEach(provider -> {
                // the endpoints without contract are listed once per application, with its first contract
                if (endpointsWithout.containsKey(provider.application()) && firstContract(provided.get(
                    provider.application())) == bucket) {
                    deviations.addAll(endpointsWithout.get(provider.application()));
                }
                operationDeviations(bucket, provider, deviations, findings);
            });
            final List<ContractUser> users = users(bucket, providers, system, applications, deviations, findings);
            if (users.isEmpty()) {
                deviations.add(new ContractDeviation(DeviationKind.UNUSED, "", bucket.specification.name()));
                findings.add(SystemFinding.of(Category.CONTRACT_UNUSED, providers.isEmpty() ? ""
                    : providers.getFirst().application(), bucket.specification.name(), bucket.specification.name()
                        + " is used by no client, step of a process or frontend; name its users under consumesApis"
                        + " or check whether it is still needed"));
            }
            if (providers.stream().noneMatch(ContractProvider::analysed)) {
                findings.add(SystemFinding.of(Category.CONTRACT_WITHOUT_PROVIDER, "", bucket.specification.name(),
                    bucket.specification.name() + " is offered by no analysed application; list it under apis of"
                        + " the application that offers it"));
            }
            contracts.add(new ApiContract(bucket.specification, bucket.origins, providers, users, deviations));
        }
        final boolean strict = workspace.system().strict();
        return system.withApiContracts(contracts, findings.stream().map(finding -> finding.inMode(strict))
            .toList());
    }

    // ------------------------------------------------------------------------------------------------ buckets

    /** A specification with all places that name it. */
    private static final class Bucket {

        private ApiSpecification specification;
        private final List<ContractOrigin> origins = new ArrayList<>();
        private final Set<String> sources = new LinkedHashSet<>();
        private final Set<String> declaredProviders = new LinkedHashSet<>();
        private final Set<String> declaredUsers = new LinkedHashSet<>();
        private final Set<String> frontendOwners = new LinkedHashSet<>();

        Bucket(final ApiSpecification specification) {
            this.specification = specification;
        }

        /** The same normalised source, or else the same title and the same version. */
        boolean same(final ApiSpecification other) {
            return sources.contains(normalised(other.source())) || specification.name().equals(other.name())
                && specification.version().equals(other.version());
        }

        /** Whether only frontends read the description, none of the workspace entries or the catalogue. */
        boolean frontendOnly() {
            return origins.stream().allMatch(ContractOrigin.Frontend.class::isInstance);
        }

        void add(final ApiSpecification other, final ContractOrigin origin) {
            if (other.operations().size() > specification.operations().size()) {
                specification = other;
            }
            sources.add(normalised(other.source()));
            origins.add(origin);
        }
    }

    /**
     * A source in one spelling: forward slashes, without {@code file:}, without {@code .} segments and with
     * {@code ..} segments resolved where a folder precedes them; addresses and coordinates stay as they are.
     */
    static String normalised(final String source) {
        final String slashed = source.replace('\\', '/').replaceFirst("^file:/+", "/");
        if (slashed.contains("://") || slashed.startsWith("artifact:")) {
            return slashed;
        }
        final Deque<String> segments = new ArrayDeque<>();
        for (final String segment : slashed.split("/", -1)) {
            if (".".equals(segment) || segment.isEmpty() && !segments.isEmpty()) {
                continue;
            }
            if ("..".equals(segment) && !segments.isEmpty() && !"..".equals(segments.peekLast())
                && !segments.peekLast().isEmpty()) {
                segments.removeLast();
            } else {
                segments.addLast(segment);
            }
        }
        return String.join("/", segments);
    }

    private static List<Bucket> buckets(final SystemModel system, final ContractSources sources) {
        final List<Bucket> buckets = new ArrayList<>();
        sources.provided().forEach((application, specifications) -> specifications.forEach(specification -> bucket(
            buckets, specification, new ContractOrigin.Workspace(application))
            .ifPresent(bucket -> bucket.declaredProviders.add(application))));
        sources.consumed().forEach((application, specifications) -> specifications.forEach(specification -> bucket(
            buckets, specification, new ContractOrigin.Consumed(application))
            .ifPresent(bucket -> bucket.declaredUsers.add(application))));
        sources.catalog().forEach(entry -> bucket(buckets, entry.specification(), new ContractOrigin.Catalog(
            entry.entity(), entry.file())).ifPresent(bucket -> bucket.declaredProviders.addAll(entry.providers())));
        for (final AnalysedFrontend frontend : system.frontends()) {
            frontend.specifications().forEach((owner, specifications) -> specifications.forEach(specification ->
                bucket(buckets, specification, new ContractOrigin.Frontend(frontend.name())).ifPresent(bucket -> {
                    if (!SpecificationOwners.UNASSIGNED.equals(owner)) {
                        bucket.frontendOwners.add(owner);
                    }
                })));
        }
        return buckets;
    }

    /** Puts a specification of HTTP operations into its bucket; descriptions of channels only are left out. */
    private static Optional<Bucket> bucket(final List<Bucket> buckets, final ApiSpecification specification,
            final ContractOrigin origin) {
        if (specification.operations().isEmpty()) {
            return Optional.empty();
        }
        final Bucket bucket = buckets.stream().filter(candidate -> candidate.same(specification)).findFirst()
            .orElseGet(() -> {
                final Bucket created = new Bucket(specification);
                buckets.add(created);
                return created;
            });
        bucket.add(specification, origin);
        return Optional.of(bucket);
    }

    // ---------------------------------------------------------------------------------------------- providers

    private static List<ContractProvider> providers(final Bucket bucket,
            final Map<String, ApplicationParticipant> applications, final Set<String> frontendNames,
            final Function<String, String> prefixes, final List<SystemFinding> findings) {
        final List<ContractProvider> providers = new ArrayList<>();
        final ApiSpecification specification = bucket.specification;
        // where the workspace, the catalogue or a frontend names the provider, another application with some of the
        // same paths, e.g. a backend for frontend that passes calls on, does not become a second provider
        final boolean named = applications.keySet().stream().anyMatch(name -> !frontendNames.contains(name)
            && (bucket.declaredProviders.contains(name) || bucket.frontendOwners.contains(name)));
        final Map<ContractProvider, Long> byCoverage = new LinkedHashMap<>();
        for (final ApplicationParticipant application : applications.values()) {
            if (frontendNames.contains(application.name())) {
                continue;
            }
            final boolean analysed = application.failure() == null;
            final List<ApiEndpoint> endpoints = endpoints(application);
            final List<OperationEndpoint> operations = specification.operations().stream()
                .map(operation -> ContractMatcher.endpoint(specification, operation, endpoints,
                    prefixes.apply(application.name()))).toList();
            // an application nobody names as provider becomes one only by its paths: the same name of a method
            // alone, e.g. a widespread getItems, does not make it offer the specification
            final long covered = operations.stream().filter(operation -> operation.found()
                && operation.stage() != MatchStage.OPERATION_ID).count();
            final boolean declared = bucket.declaredProviders.contains(application.name());
            if (declared || bucket.frontendOwners.contains(application.name())) {
                providers.add(new ContractProvider(application.name(), declared, analysed, operations));
            } else if (!named && analysed && covered > 0 && covered * 2 >= operations.size()) {
                byCoverage.put(new ContractProvider(application.name(), false, analysed, operations), covered);
            }
        }
        providers.addAll(bestCovering(specification, byCoverage, findings));
        return providers;
    }

    /**
     * The applications that carry out the most operations of a specification nobody names a provider of. An
     * application that carries out fewer of them, e.g. a backend for frontend that passes some calls on, is no
     * provider. Several applications that carry out all operations each offer the specification; several that carry
     * out the same smaller part of it stay providers, but which of them offers it cannot be told, and a finding says
     * so.
     *
     * @param specification the specification
     * @param byCoverage    the candidates in the order of the applications, each with the number of operations it
     *                      carries out by path
     * @param findings      the findings to add to
     * @return the providers among the candidates
     */
    private static List<ContractProvider> bestCovering(final ApiSpecification specification,
            final Map<ContractProvider, Long> byCoverage, final List<SystemFinding> findings) {
        final long best = byCoverage.values().stream().mapToLong(Long::longValue).max().orElse(0);
        final List<ContractProvider> result = byCoverage.entrySet().stream().filter(entry -> entry.getValue() == best)
            .map(Map.Entry::getKey).toList();
        if (result.size() > 1 && best < specification.operations().size()) {
            final List<String> names = result.stream().map(ContractProvider::application).toList();
            findings.add(SystemFinding.of(Category.PROVIDER_AMBIGUOUS, "", specification.name(), String.join(
                ", ", names) + " each carry out " + best + " of " + specification.operations().size()
                + " operations of " + specification.name() + "; which of them offers it cannot be told - list the"
                + " specification under apis of the application that offers it"));
        }
        return result;
    }

    /** The HTTP endpoints of an application, as the frontends are matched with them; pages are left out. */
    static List<ApiEndpoint> endpoints(final ApplicationParticipant application) {
        final List<ApiEndpoint> result = new ArrayList<>();
        for (final OfferedInterface offered : application.offered()) {
            for (final Operation operation : offered.operations()) {
                if (operation.http() != null && !operation.http().page()) {
                    result.add(new ApiEndpoint(application.name(), operation.http().method(), operation.http().path(),
                        offered.adapter().qualifiedName(), operation.name(), offered.type().qualifiedName()));
                }
            }
        }
        return result;
    }

    /** The first contract of an application that not only a frontend reads; {@code null} without one. */
    private static Bucket firstContract(final List<Bucket> buckets) {
        return buckets == null ? null : buckets.stream().filter(bucket -> !bucket.frontendOnly()).findFirst()
            .orElse(null);
    }

    /**
     * The operations of a contract no endpoint of its provider carries out. For a description only a frontend reads,
     * the frontend already reports its calls without endpoint; the deviation is kept, the finding not repeated.
     */
    private static void operationDeviations(final Bucket bucket, final ContractProvider provider,
            final List<ContractDeviation> deviations, final List<SystemFinding> findings) {
        final ApiSpecification specification = bucket.specification;
        if (!provider.analysed()) {
            return;
        }
        for (final OperationEndpoint operation : provider.operations()) {
            if (operation.ambiguous()) {
                if (bucket.frontendOnly()) {
                    continue;
                }
                findings.add(SystemFinding.of(Category.CONTRACT_AMBIGUOUS, provider.application(),
                    operation.operation().id(), "several endpoints of " + provider.application() + " fit "
                        + operation.operation().id() + " of " + specification.name() + "; give the operation an"
                        + " operationId the method of the code is named after"));
            } else if (!operation.found()) {
                deviations.add(new ContractDeviation(DeviationKind.OPERATION_WITHOUT_ENDPOINT,
                    provider.application(), operation.operation().id()));
                if (bucket.frontendOnly()) {
                    continue;
                }
                findings.add(SystemFinding.of(Category.CONTRACT_OPERATION_WITHOUT_ENDPOINT, provider.application(),
                    operation.operation().id(), provider.application() + " carries out " + operation.operation().verb()
                        + " " + operation.operation().path() + " of " + specification.name() + " nowhere in its code;"
                        + " implement it or remove it from the specification"));
            }
        }
    }

    /** The endpoints of each analysed provider no contract it provides describes, with a finding each. */
    private static Map<String, List<ContractDeviation>> endpointsWithoutContract(
            final Map<String, List<Bucket>> provided, final Map<Bucket, List<ContractProvider>> providersOf,
            final Map<String, ApplicationParticipant> applications, final List<SystemFinding> findings) {
        final Map<String, List<ContractDeviation>> result = new LinkedHashMap<>();
        provided.forEach((application, buckets) -> {
            final ApplicationParticipant participant = applications.get(application);
            // an application whose descriptions only frontends read had no contract before; it gets no finding
            if (participant == null || participant.failure() != null || firstContract(buckets) == null) {
                return;
            }
            final Set<ApiEndpoint> described = new LinkedHashSet<>();
            buckets.forEach(bucket -> providersOf.get(bucket).stream().filter(provider -> provider.application()
                .equals(application)).forEach(provider -> provider.operations().stream()
                    .filter(OperationEndpoint::found).forEach(operation -> described.add(operation.endpoint()))));
            for (final ApiEndpoint endpoint : endpoints(participant)) {
                if (described.contains(endpoint)) {
                    continue;
                }
                final String subject = endpoint.verb() + " " + endpoint.path();
                result.computeIfAbsent(application, key -> new ArrayList<>()).add(new ContractDeviation(
                    DeviationKind.ENDPOINT_WITHOUT_CONTRACT, application, subject));
                findings.add(SystemFinding.of(Category.ENDPOINT_WITHOUT_CONTRACT, application, subject, application
                    + " offers " + subject + " (" + simple(endpoint.type()) + "." + endpoint.method() + "), which no"
                    + " specification it provides describes; add it to the specification or check whether others"
                    + " are meant to call it"));
            }
        });
        return result;
    }

    // -------------------------------------------------------------------------------------------------- users

    private static List<ContractUser> users(final Bucket bucket, final List<ContractProvider> providers,
            final SystemModel system, final Map<String, ApplicationParticipant> applications,
            final List<ContractDeviation> deviations, final List<SystemFinding> findings) {
        final ApiSpecification specification = bucket.specification;
        final Map<String, ContractUser> users = new LinkedHashMap<>();
        final Set<String> frontendNames = system.frontends().stream().map(AnalysedFrontend::name)
            .collect(Collectors.toSet());
        // clients whose derived relations reach operations of a provider
        final Map<String, List<ApiOperation>> byClient = new LinkedHashMap<>();
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            if (!(relation.source() instanceof InterfaceRelation.Derived derived) || relation.from().type() == null
                || frontendNames.contains(relation.from().participant())
                || relation.from().participant().equals(relation.to().participant())) {
                continue;
            }
            final Optional<ContractProvider> provider = providers.stream().filter(candidate -> candidate
                .application().equals(relation.to().participant())).findFirst();
            if (provider.isEmpty()) {
                continue;
            }
            final List<ApiOperation> reached = new ArrayList<>();
            for (final InterfaceRelation.OperationMatch match : derived.matches()) {
                provider.get().operations().stream().filter(operation -> operation.found()
                    && operation.endpoint().method().equals(match.offeredOperation())
                    && operation.endpoint().verb().equalsIgnoreCase(match.method())
                    && ApiPaths.samePath(operation.endpoint().path(), match.path())
                    && (relation.to().type() == null || operation.endpoint().type().equals(relation.to().type()
                        .qualifiedName())))
                    .forEach(operation -> reached.add(operation.operation()));
            }
            if (!reached.isEmpty()) {
                final String key = relation.from().participant() + "|" + relation.from().type().qualifiedName();
                byClient.computeIfAbsent(key, ignored -> new ArrayList<>()).addAll(reached);
                put(users, new ContractUser(relation.from().participant(), new UseVia.Client(relation.from().type()),
                    false, ordered(specification, byClient.get(key))));
            }
        }
        // steps of processes whose performers reach such a client
        for (final ProcessLink link : system.processLinks()) {
            for (final StepCall call : link.stepCalls()) {
                final List<ApiOperation> reached = call.channel() ? null
                    : byClient.get(call.caller() + "|" + call.client());
                if (reached != null) {
                    put(users, new ContractUser(call.caller(), new UseVia.ProcessStep(call.process(), call.element(),
                        TypeRef.of(call.client()).simpleName()), false, ordered(specification, reached)));
                }
            }
        }
        // frontends whose calls reach the operations
        for (final AnalysedFrontend frontend : system.frontends()) {
            if (frontend.match() == null) {
                continue;
            }
            // the frontend may read its own copy of the description, with or without the path of the server; the
            // identifier of an operation only counts within a description of the same title, as other descriptions
            // may name their operations alike
            final List<ApiOperation> reached = frontend.match().operations().stream()
                .filter(target -> !target.callers().isEmpty())
                .flatMap(target -> ContractMatcher.operation(specification, target.operation().verb(),
                    target.operation().path(), specification.name().equals(target.operation().specification())
                        ? target.operation().operationId() : null).stream()).distinct().toList();
            if (!reached.isEmpty()) {
                put(users, new ContractUser(frontend.name(), new UseVia.FrontendCall(frontend.name()), false,
                    ordered(specification, reached)));
            }
        }
        // applications that name the specification as used
        for (final String application : bucket.declaredUsers) {
            final List<ContractUser> own = users.values().stream().filter(user -> user.participant()
                .equals(application) && user.via() instanceof UseVia.Client).toList();
            if (!own.isEmpty()) {
                own.forEach(user -> put(users, user.asDeclared()));
                continue;
            }
            final List<ContractUser> direct = direct(specification, applications.get(application), findings);
            if (!direct.isEmpty()) {
                direct.forEach(user -> put(users, user));
                continue;
            }
            put(users, new ContractUser(application, new UseVia.Declaration(), true, null));
            // the clients of an application whose analysis failed are not known; nothing can be said about them
            final ApplicationParticipant participant = applications.get(application);
            if (participant == null || participant.failure() != null) {
                continue;
            }
            deviations.add(new ContractDeviation(DeviationKind.CONSUMED_WITHOUT_CLIENT, application, ""));
            findings.add(SystemFinding.of(Category.CONSUMED_CONTRACT_WITHOUT_CLIENT, application,
                specification.name(), application + " names " + specification.name() + " under consumesApis, but none"
                    + " of its clients calls an operation of it; check the client or remove the entry"));
        }
        return List.copyOf(users.values());
    }

    /**
     * The clients of an application whose operations call operations of the specification directly; a method of a
     * client that fits several operations is reported and taken for none.
     */
    private static List<ContractUser> direct(final ApiSpecification specification,
            final ApplicationParticipant application, final List<SystemFinding> findings) {
        if (application == null) {
            return List.of();
        }
        final List<ContractUser> result = new ArrayList<>();
        for (final UsedInterface client : application.clients()) {
            final List<ApiOperation> reached = new ArrayList<>();
            for (final Operation operation : client.operations()) {
                final List<ApiOperation> fitting = ContractMatcher.operations(specification, operation.http() == null
                    ? null : operation.http().method(), operation.http() == null ? null : operation.http().path(),
                    operation.name());
                if (fitting.size() == 1) {
                    reached.add(fitting.getFirst());
                } else if (fitting.size() > 1) {
                    findings.add(SystemFinding.of(Category.CONTRACT_AMBIGUOUS, application.name(),
                        client.client().qualifiedName() + "." + operation.name(), client.client().simpleName() + "."
                            + operation.name() + " of " + application.name() + " fits several operations of "
                            + specification.name() + " (" + String.join(", ", fitting.stream().map(ApiOperation::id)
                                .toList()) + "); none is taken - give the method the name of the operationId"));
                }
            }
            if (!reached.isEmpty()) {
                result.add(new ContractUser(application.name(), new UseVia.Client(client.client()), true,
                    ordered(specification, reached)));
            }
        }
        return result;
    }

    private static void put(final Map<String, ContractUser> users, final ContractUser user) {
        users.put(user.participant() + "|" + user.via().type() + "|" + user.via().shown(), user);
    }

    /** The operations in the order of the specification, each once. */
    private static List<ApiOperation> ordered(final ApiSpecification specification,
            final List<ApiOperation> operations) {
        return specification.operations().stream().filter(operations::contains).toList();
    }

    private static String simple(final String qualified) {
        return qualified.substring(qualified.lastIndexOf('.') + 1);
    }
}
