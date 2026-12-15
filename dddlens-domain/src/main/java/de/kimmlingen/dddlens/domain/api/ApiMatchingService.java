package de.kimmlingen.dddlens.domain.api;

import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendReach;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Matches the calls of a frontend to the operations of the specifications and the operations to the endpoints of the
 * backends. A call goes to the backend whose prefix covers its path, the longest prefix first; the backend gets the
 * path as the prefix mapping forwards it. A call and an operation fit if verb and the shape of the path agree, a call
 * of a generated client by the identifier of the operation. An operation and an endpoint fit by verb and shape of the
 * path, or if the method of the endpoint has the identifier of the operation as name. Only what the code shows is
 * matched; everything else is a finding.
 */
public final class ApiMatchingService {

    private final FrontendReach reach = new FrontendReach();

    /**
     * Matches a frontend.
     *
     * @param frontend       the frontend
     * @param prefixes       which backend serves which prefix
     * @param specifications the specifications per application
     * @param endpoints      the endpoints per application
     * @return calls and operations with their targets, and the findings
     */
    public ApiMatch match(final FrontendApplication frontend, final List<PrefixMapping> prefixes,
            final Map<String, List<ApiSpecification>> specifications, final Map<String, List<ApiEndpoint>> endpoints) {
        final List<PrefixMapping> longestFirst = prefixes.stream()
            .sorted(Comparator.comparingInt((PrefixMapping mapping) -> mapping.prefix().length()).reversed()).toList();
        final List<ApiMatch.CallTarget> targets = new ArrayList<>();
        final List<ApiFinding> findings = new ArrayList<>();
        final Map<ApiOperation, List<ApiCall>> callers = new LinkedHashMap<>();
        final Map<ApiOperation, String> owners = new LinkedHashMap<>();
        specifications.forEach((application, specs) -> specs.forEach(spec -> spec.operations()
            .forEach(operation -> owners.put(operation, application))));
        for (final ApiCall call : frontend.calls()) {
            if (call.generated()) {
                continue;
            }
            if (!call.resolved()) {
                findings.add(new ApiFinding(ApiFinding.Kind.UNRESOLVED_CALL, call.source().toString(),
                    call.unresolved() == null ? "the path is not known from the code" : call.unresolved()));
                targets.add(new ApiMatch.CallTarget(call, null, null, null));
                continue;
            }
            final Optional<PrefixMapping> mapping = call.path() == null ? Optional.empty() : longestFirst.stream()
                .filter(candidate -> candidate.covers(ApiPaths.normalise(call.path()))).findFirst();
            final String application = mapping.map(PrefixMapping::application).orElse(null);
            final List<ApiOperation> candidates = candidates(call, mapping, application, specifications);
            final Optional<ApiEndpoint> shared = sharedEndpoint(candidates, owners, endpoints);
            if (candidates.size() > 1 && shared.isPresent()) {
                // the same operation in several specifications, e.g. copied into an extending one: one endpoint
                // serves them all, so the call is no ambiguous one and uses each of them
                candidates.forEach(candidate -> callers.computeIfAbsent(candidate, key -> new ArrayList<>())
                    .add(call));
                targets.add(new ApiMatch.CallTarget(call, owners.get(candidates.getFirst()), candidates.getFirst(),
                    shared.get()));
                continue;
            }
            if (candidates.size() > 1) {
                findings.add(new ApiFinding(ApiFinding.Kind.AMBIGUOUS, call.source().toString(), candidates.size()
                    + " operations fit: " + String.join(", ", candidates.stream().map(ApiOperation::id).toList())));
                targets.add(new ApiMatch.CallTarget(call, application, null, null));
                continue;
            }
            if (candidates.isEmpty()) {
                findings.add(new ApiFinding(ApiFinding.Kind.NO_ENDPOINT, call.source().toString(), "no operation of "
                    + (application == null ? "a specification" : "the specifications of " + application) + " fits "
                    + call.verb() + " " + (call.path() == null ? call.operation() : call.path())));
                targets.add(new ApiMatch.CallTarget(call, application, null, null));
                continue;
            }
            final ApiOperation operation = candidates.getFirst();
            final String owner = owners.get(operation);
            callers.computeIfAbsent(operation, key -> new ArrayList<>()).add(call);
            targets.add(new ApiMatch.CallTarget(call, owner, operation,
                endpoint(operation, endpoints.getOrDefault(owner, List.of())).orElse(null)));
        }
        final List<String> used = targets.stream().map(ApiMatch.CallTarget::application)
            .filter(Objects::nonNull).distinct().toList();
        final List<ApiMatch.OperationTarget> operations = new ArrayList<>();
        owners.forEach((operation, application) -> {
            if (!used.contains(application)) {
                return;
            }
            final ApiEndpoint endpoint = endpoint(operation, endpoints.getOrDefault(application, List.of()))
                .orElse(null);
            final List<ApiCall> of = callers.getOrDefault(operation, List.of());
            operations.add(new ApiMatch.OperationTarget(application, operation, endpoint, of));
            if (of.isEmpty()) {
                findings.add(new ApiFinding(ApiFinding.Kind.UNUSED_OPERATION, operation.id(),
                    "in the specification of " + application + ", no call of the frontend uses it"));
            }
            if (endpoint == null && !endpoints.getOrDefault(application, List.of()).isEmpty()) {
                findings.add(new ApiFinding(ApiFinding.Kind.NO_ENDPOINT, operation.id(),
                    application + " has no endpoint for " + operation.verb() + " " + operation.path()));
            }
        });
        reach.unreachable(frontend).forEach(call -> findings.add(new ApiFinding(ApiFinding.Kind.UNREACHABLE_CALL,
            call.source().toString(), "no route reaches " + call.owner() + "." + call.member())));
        return new ApiMatch(targets, operations, findings);
    }

    private static List<ApiOperation> candidates(final ApiCall call, final Optional<PrefixMapping> mapping,
            final String application, final Map<String, List<ApiSpecification>> specifications) {
        final List<ApiSpecification> specs = application != null
            ? specifications.getOrDefault(application, List.of())
            : specifications.values().stream().flatMap(List::stream).toList();
        if (call.operation() != null) {
            return specs.stream().flatMap(spec -> spec.operations().stream())
                .filter(operation -> call.operation().equals(operation.operationId())).toList();
        }
        final String path = mapping.map(found -> found.forward(ApiPaths.normalise(call.path())))
            .orElse(ApiPaths.normalise(call.path()));
        final String shape = ApiPaths.shape(path);
        return specs.stream().flatMap(spec -> spec.operations().stream())
            .filter(operation -> operation.verb().equals(call.verb())
                && ApiPaths.shape(ApiPaths.normalise(operation.path())).equals(shape)).toList();
    }

    /** The endpoint every candidate leads to, if they all lead to one; empty for none or for different ones. */
    private static Optional<ApiEndpoint> sharedEndpoint(final List<ApiOperation> candidates,
            final Map<ApiOperation, String> owners, final Map<String, List<ApiEndpoint>> endpoints) {
        final List<Optional<ApiEndpoint>> found = candidates.stream().map(candidate -> endpoint(candidate,
            endpoints.getOrDefault(owners.get(candidate), List.of()))).distinct().toList();
        return found.size() == 1 ? found.getFirst() : Optional.empty();
    }

    private static Optional<ApiEndpoint> endpoint(final ApiOperation operation, final List<ApiEndpoint> endpoints) {
        final List<ApiEndpoint> fitting = endpoints.stream().filter(endpoint -> fits(operation, endpoint.verb(),
            endpoint.path())).toList();
        if (fitting.size() == 1) {
            return Optional.of(fitting.getFirst());
        }
        return endpoints.stream().filter(endpoint -> operation.operationId() != null
            && operation.operationId().equals(endpoint.method())).findFirst();
    }

    /**
     * Tells whether an endpoint or a call fits an operation: the same HTTP method and a path of the same shape.
     *
     * @param operation the operation of a specification
     * @param verb      the HTTP method of the endpoint or call
     * @param path      its path
     * @return whether both fit
     */
    public static boolean fits(final ApiOperation operation, final String verb, final String path) {
        return operation.verb().equalsIgnoreCase(verb) && ApiPaths.samePath(operation.path(), path);
    }
}
