package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiMatchingService;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiPaths;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import java.util.List;
import java.util.Optional;

/**
 * Matches the operations of a specification with the code, in the stages of {@link MatchStage}: on the side of the
 * provider with its endpoints, on the side of a user with the operations of its clients. The first stage that finds
 * something decides; several endpoints in that stage are ambiguous, and none is chosen.
 */
public final class ContractMatcher {

    private ContractMatcher() {
    }

    /**
     * Finds the endpoint of a provider that carries out an operation.
     *
     * @param specification the specification of the operation
     * @param operation     the operation
     * @param endpoints     the endpoints of the provider
     * @param pathPrefix    the path prefix under which other applications reach the provider; {@code null} for none
     * @return the operation with its endpoint, without one if none or several fit
     */
    public static OperationEndpoint endpoint(final ApiSpecification specification, final ApiOperation operation,
            final List<ApiEndpoint> endpoints, final String pathPrefix) {
        for (final MatchStage stage : MatchStage.values()) {
            final List<ApiEndpoint> fitting = endpoints.stream().filter(endpoint -> fits(stage, specification,
                operation, endpoint.verb(), endpoint.path(), endpoint.method(), pathPrefix)).distinct().toList();
            if (fitting.size() == 1) {
                return new OperationEndpoint(operation, fitting.getFirst(), stage);
            }
            if (fitting.size() > 1) {
                return new OperationEndpoint(operation, null, stage);
            }
        }
        return new OperationEndpoint(operation, null, null);
    }

    /**
     * Finds the operation of a specification a call of a client makes. The path prefix of a provider plays no part:
     * the client calls the specification as it is written, with or without the path of its server.
     *
     * @param specification the specification
     * @param verb          the HTTP method of the call; {@code null} if not known
     * @param path          the path of the call; {@code null} if not known
     * @param method        the name of the method of the client
     * @return the operation; empty if none or several fit in the first stage that finds any
     */
    public static Optional<ApiOperation> operation(final ApiSpecification specification, final String verb,
            final String path, final String method) {
        final List<ApiOperation> fitting = operations(specification, verb, path, method);
        return fitting.size() == 1 ? Optional.of(fitting.getFirst()) : Optional.empty();
    }

    /**
     * The operations of a specification that fit a call of a client in the first stage that finds any; more than one
     * is ambiguous.
     *
     * @param specification the specification
     * @param verb          the HTTP method of the call; {@code null} if not known
     * @param path          the path of the call; {@code null} if not known
     * @param method        the name of the method of the client
     * @return the fitting operations in the order of the specification; empty if none fits
     */
    public static List<ApiOperation> operations(final ApiSpecification specification, final String verb,
            final String path, final String method) {
        for (final MatchStage stage : MatchStage.values()) {
            if (stage == MatchStage.WITH_PATH_PREFIX) {
                continue;
            }
            final List<ApiOperation> fitting = specification.operations().stream().filter(operation -> fits(stage,
                specification, operation, verb, path, method, null)).distinct().toList();
            if (!fitting.isEmpty()) {
                return fitting;
            }
        }
        return List.of();
    }

    private static boolean fits(final MatchStage stage, final ApiSpecification specification,
            final ApiOperation operation, final String verb, final String path, final String method,
            final String pathPrefix) {
        return switch (stage) {
            case WITH_SERVER_BASE -> verb != null && path != null && ApiMatchingService.fits(operation, verb, path);
            case WITHOUT_SERVER_BASE -> verb != null && path != null && !specification.base().isEmpty()
                && operation.verb().equalsIgnoreCase(verb)
                && ApiPaths.samePath(specification.withoutBase(operation), path);
            case WITH_PATH_PREFIX -> verb != null && path != null && pathPrefix != null
                && operation.verb().equalsIgnoreCase(verb)
                && (ApiPaths.samePath(operation.path(), pathPrefix + "/" + path)
                    || ApiPaths.samePath(specification.withoutBase(operation), pathPrefix + "/" + path));
            case OPERATION_ID -> operation.operationId() != null && operation.operationId().equals(method);
        };
    }
}
