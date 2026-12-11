package de.kimmlingen.dddlens.domain.api;

import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Completes the endpoints of interfaces generated from a description of interfaces: read from the sources, a
 * controller that implements such an interface has the path of its class and the names of its methods, but not the
 * HTTP methods and paths the interface declares ({@link HttpEndpoint#GENERATED}). The generator names the method of
 * an operation after its identifier, so the operation of a description with that identifier gives HTTP method and
 * path below the path of the class.
 */
public final class GeneratedEndpoints {

    private GeneratedEndpoints() {
    }

    /**
     * Completes the endpoints of each application with the operations of the descriptions; an endpoint whose method
     * no operation names is left out, all others stay as they are.
     *
     * @param endpoints      the endpoints per application
     * @param specifications the descriptions of interfaces
     * @return the completed endpoints per application, in the same order
     */
    public static Map<String, List<ApiEndpoint>> complete(final Map<String, List<ApiEndpoint>> endpoints,
            final List<ApiSpecification> specifications) {
        final Map<String, ApiOperation> byIdentifier = byIdentifier(specifications);
        final Map<String, List<ApiEndpoint>> result = new LinkedHashMap<>();
        endpoints.forEach((application, own) -> {
            final List<ApiEndpoint> completed = new ArrayList<>();
            for (final ApiEndpoint endpoint : own) {
                if (!HttpEndpoint.GENERATED.equals(endpoint.verb())) {
                    completed.add(endpoint);
                    continue;
                }
                final ApiOperation operation = byIdentifier.get(endpoint.method());
                if (operation != null) {
                    completed.add(new ApiEndpoint(endpoint.application(), operation.verb(),
                        join(endpoint.path(), operation.path()), endpoint.adapter(), endpoint.method(),
                        endpoint.type()));
                }
            }
            result.put(application, completed);
        });
        return result;
    }

    /**
     * Completes the endpoints of generated interfaces in the model of an application, so that the system overview
     * shows them with HTTP method and path and matches the clients of other applications with them. An endpoint whose
     * method no operation names stays as it is.
     *
     * @param model          the model of an application
     * @param specifications the descriptions of interfaces
     * @return the model with the completed endpoints; the same model if there is nothing to complete
     */
    public static ArchitectureModel complete(final ArchitectureModel model,
            final List<ApiSpecification> specifications) {
        final Map<String, ApiOperation> byIdentifier = byIdentifier(specifications);
        if (byIdentifier.isEmpty() || model.adapters().inbound().stream()
            .flatMap(adapter -> adapter.endpoints().stream()).noneMatch(GeneratedEndpoints::generated)) {
            return model;
        }
        final List<InboundAdapterInfo> inbound = model.adapters().inbound().stream()
            .map(adapter -> adapter.withEndpoints(adapter.endpoints().stream()
                .map(operation -> complete(operation, byIdentifier)).toList()))
            .toList();
        return model.withAdapters(model.adapters().withInbound(inbound));
    }

    private static Operation complete(final Operation operation, final Map<String, ApiOperation> byIdentifier) {
        final ApiOperation declared = generated(operation) ? byIdentifier.get(operation.name()) : null;
        if (declared == null) {
            return operation;
        }
        return new Operation(operation.name(), operation.returnType(), operation.parameters(),
            new HttpEndpoint(declared.verb(), join(operation.http().path(), declared.path()), ""));
    }

    private static boolean generated(final Operation operation) {
        return operation.http() != null && operation.http().generated();
    }

    private static Map<String, ApiOperation> byIdentifier(final List<ApiSpecification> specifications) {
        final Map<String, ApiOperation> result = new LinkedHashMap<>();
        specifications.forEach(specification -> specification.operations().stream()
            .filter(operation -> operation.operationId() != null)
            .forEach(operation -> result.putIfAbsent(operation.operationId(), operation)));
        return result;
    }

    /**
     * The path of the class and the path of the operation, joined with one slash. The path of an operation holds the
     * path of the server of its description, e.g. {@code /petclinic/api/owners} for the class path {@code /api}: then
     * the endpoint is the part from the class path on, as the server path holds the context of the application.
     */
    static String join(final String type, final String operation) {
        final String base = type == null || type.equals("/") ? "" : type.replaceAll("/+$", "");
        final String own = operation == null || operation.isEmpty() ? "" : operation.startsWith("/") ? operation
            : "/" + operation;
        final int within = base.isEmpty() ? -1 : own.indexOf(base + "/");
        if (within >= 0) {
            return own.substring(within);
        }
        final String joined = base + own;
        return joined.isEmpty() ? "/" : joined;
    }
}
