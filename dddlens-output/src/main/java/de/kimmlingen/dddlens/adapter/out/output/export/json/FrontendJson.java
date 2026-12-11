package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiFinding;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendComponent;
import de.kimmlingen.dddlens.domain.frontend.FrontendService;
import de.kimmlingen.dddlens.domain.frontend.Route;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import de.kimmlingen.dddlens.domain.frontend.StoreElement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The section {@code frontends} of the system export: everything read of a frontend and where its calls lead, so
 * that the views of the web UI can follow a route without the sources. Written and read here, so that both stay
 * together.
 */
final class FrontendJson {

    private FrontendJson() {
    }

    /**
     * Writes a frontend.
     *
     * @param frontend the frontend, read and matched
     * @return its entry
     */
    static Map<String, Object> write(final AnalysedFrontend frontend) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("name", frontend.name());
        entry.put("problems", frontend.problems());
        final Map<String, Object> specifications = new LinkedHashMap<>();
        frontend.specifications().forEach((application, specs) -> specifications.put(application, specs.stream()
            .map(spec -> {
                final Map<String, Object> item = new LinkedHashMap<>();
                item.put("name", spec.name());
                item.put("source", spec.source());
                item.put("operations", spec.operations().stream().map(FrontendJson::operation).toList());
                return item;
            }).toList()));
        entry.put("specifications", specifications);
        if (!frontend.read()) {
            return entry;
        }
        final FrontendApplication read = frontend.frontend();
        entry.put("framework", read.framework());
        entry.put("shell", read.shell());
        entry.put("missingPackages", read.missingPackages());
        entry.put("routes", read.routes().stream().map(FrontendJson::route).toList());
        entry.put("components", read.components().stream().map(component -> {
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", component.name());
            item.put("selector", component.selector());
            item.put("external", component.external());
            source(item, component.source());
            item.put("children", component.children());
            item.put("injected", component.injected());
            item.put("calls", component.calls());
            return item;
        }).toList());
        entry.put("services", read.services().stream().map(service -> {
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", service.name());
            source(item, service.source());
            item.put("injected", service.injected());
            item.put("members", service.members());
            return item;
        }).toList());
        entry.put("store", read.store().stream().map(element -> {
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("kind", element.kind().name().toLowerCase(Locale.ROOT));
            item.put("name", element.name());
            source(item, element.source());
            item.put("triggers", element.triggers());
            item.put("calls", element.calls());
            return item;
        }).toList());
        final List<Map<String, Object>> calls = new ArrayList<>();
        for (final ApiCall call : read.calls()) {
            final Map<String, Object> item = call(call);
            frontend.match().calls().stream().filter(target -> target.call().equals(call)).findFirst()
                .ifPresent(target -> {
                    if (target.application() != null) {
                        item.put("application", target.application());
                    }
                    if (target.operation() != null) {
                        item.put("operation", operation(target.operation()));
                    }
                    if (target.endpoint() != null) {
                        item.put("endpoint", endpoint(target.endpoint()));
                    }
                });
            calls.add(item);
        }
        entry.put("calls", calls);
        entry.put("operations", frontend.match().operations().stream().map(target -> {
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("application", target.application());
            item.put("operation", operation(target.operation()));
            if (target.endpoint() != null) {
                item.put("endpoint", endpoint(target.endpoint()));
            }
            item.put("callers", target.callers().stream().map(caller -> read.calls().indexOf(caller)).toList());
            return item;
        }).toList());
        entry.put("findings", frontend.match().findings().stream().map(finding -> {
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("kind", finding.kind().name().toLowerCase(Locale.ROOT).replace('_', '-'));
            item.put("element", finding.element());
            item.put("reason", finding.reason());
            return item;
        }).toList());
        return entry;
    }

    private static Map<String, Object> route(final Route route) {
        final Map<String, Object> item = new LinkedHashMap<>();
        item.put("path", route.path());
        if (route.component() != null) {
            item.put("component", route.component());
        }
        if (route.redirect() != null) {
            item.put("redirect", route.redirect());
        }
        item.put("lazy", route.lazy());
        source(item, route.source());
        item.put("children", route.children().stream().map(FrontendJson::route).toList());
        return item;
    }

    private static Map<String, Object> call(final ApiCall call) {
        final Map<String, Object> item = new LinkedHashMap<>();
        item.put("owner", call.owner());
        item.put("member", call.member());
        item.put("method", call.verb());
        if (call.path() != null) {
            item.put("path", call.path());
        }
        if (call.unresolved() != null) {
            item.put("unresolved", call.unresolved());
        }
        if (call.operation() != null) {
            item.put("operationId", call.operation());
        }
        item.put("generated", call.generated());
        source(item, call.source());
        return item;
    }

    private static Map<String, Object> operation(final ApiOperation operation) {
        final Map<String, Object> item = new LinkedHashMap<>();
        item.put("specification", operation.specification());
        if (operation.operationId() != null) {
            item.put("operationId", operation.operationId());
        }
        item.put("method", operation.verb());
        item.put("path", operation.path());
        return item;
    }

    private static Map<String, Object> endpoint(final ApiEndpoint endpoint) {
        final Map<String, Object> item = new LinkedHashMap<>();
        item.put("application", endpoint.application());
        item.put("method", endpoint.verb());
        item.put("path", endpoint.path());
        item.put("adapter", endpoint.adapter());
        item.put("handler", endpoint.method());
        item.put("interface", endpoint.type());
        return item;
    }

    private static void source(final Map<String, Object> item, final SourceLocation source) {
        if (source != null) {
            item.put("file", source.file());
            item.put("line", source.line());
        }
    }

    /**
     * Reads a frontend.
     *
     * @param node its entry
     * @return the frontend with its match
     */
    static AnalysedFrontend read(final JsonNode node) {
        final Map<String, List<ApiSpecification>> specifications = new LinkedHashMap<>();
        node.path("specifications").fields().forEachRemaining(application -> {
            final List<ApiSpecification> specs = new ArrayList<>();
            application.getValue().forEach(spec -> specs.add(new ApiSpecification(spec.path("name").asText(),
                spec.path("source").asText(), list(spec.path("operations"), FrontendJson::operation))));
            specifications.put(application.getKey(), specs);
        });
        final List<String> problems = texts(node.path("problems"));
        if (!node.has("routes")) {
            return new AnalysedFrontend(node.path("name").asText(), null, specifications, null, problems);
        }
        final List<ApiCall> calls = list(node.path("calls"), FrontendJson::call);
        final FrontendApplication frontend = new FrontendApplication(node.path("name").asText(),
            node.path("framework").asText(null), list(node.path("routes"), FrontendJson::route),
            list(node.path("components"), component -> new FrontendComponent(component.path("name").asText(),
                component.path("selector").asText(null), source(component), component.path("external").asBoolean(),
                null, texts(component.path("children")), texts(component.path("injected")),
                texts(component.path("calls")))),
            list(node.path("services"), service -> {
                final Map<String, List<String>> members = new LinkedHashMap<>();
                service.path("members").fields().forEachRemaining(member -> members.put(member.getKey(),
                    texts(member.getValue())));
                return new FrontendService(service.path("name").asText(), source(service),
                    texts(service.path("injected")), members);
            }),
            list(node.path("store"), element -> new StoreElement(StoreElement.Kind.valueOf(element.path("kind")
                .asText().toUpperCase(Locale.ROOT)), element.path("name").asText(), source(element),
                texts(element.path("triggers")), texts(element.path("calls")))),
            calls, texts(node.path("missingPackages")), texts(node.path("shell")));
        final List<ApiMatch.CallTarget> targets = new ArrayList<>();
        final JsonNode callNodes = node.path("calls");
        for (int index = 0; index < calls.size(); index++) {
            final JsonNode call = callNodes.get(index);
            targets.add(new ApiMatch.CallTarget(calls.get(index), call.path("application").asText(null),
                call.has("operation") ? operation(call.path("operation")) : null,
                call.has("endpoint") ? endpoint(call.path("endpoint")) : null));
        }
        final List<ApiMatch.OperationTarget> operations = list(node.path("operations"), operation -> {
            final List<ApiCall> callers = new ArrayList<>();
            operation.path("callers").forEach(caller -> callers.add(calls.get(caller.asInt())));
            return new ApiMatch.OperationTarget(operation.path("application").asText(),
                operation(operation.path("operation")), operation.has("endpoint")
                    ? endpoint(operation.path("endpoint")) : null, callers);
        });
        final List<ApiFinding> findings = list(node.path("findings"), finding -> new ApiFinding(ApiFinding.Kind
            .valueOf(finding.path("kind").asText().toUpperCase(Locale.ROOT).replace('-', '_')),
            finding.path("element").asText(), finding.path("reason").asText()));
        return new AnalysedFrontend(node.path("name").asText(), frontend, specifications,
            new ApiMatch(targets, operations, findings), problems);
    }

    private static Route route(final JsonNode node) {
        return new Route(node.path("path").asText(), node.path("component").asText(null),
            node.path("redirect").asText(null), node.path("lazy").asBoolean(), list(node.path("children"),
                FrontendJson::route), source(node));
    }

    private static ApiCall call(final JsonNode node) {
        return new ApiCall(node.path("owner").asText(), node.path("member").asText(), node.path("method").asText(),
            node.path("path").asText(null), node.path("unresolved").asText(null),
            node.path("operationId").asText(null), Objects.requireNonNullElse(source(node),
                new SourceLocation("", 0)), node.path("generated").asBoolean());
    }

    private static ApiOperation operation(final JsonNode node) {
        return new ApiOperation(node.path("specification").asText(), node.path("operationId").asText(null),
            node.path("method").asText(), node.path("path").asText());
    }

    private static ApiEndpoint endpoint(final JsonNode node) {
        return new ApiEndpoint(node.path("application").asText(), node.path("method").asText(),
            node.path("path").asText(), node.path("adapter").asText(), node.path("handler").asText(),
            node.path("interface").asText(null));
    }

    private static SourceLocation source(final JsonNode node) {
        return node.has("file") ? new SourceLocation(node.path("file").asText(), node.path("line").asInt()) : null;
    }

    private static List<String> texts(final JsonNode node) {
        final List<String> texts = new ArrayList<>();
        node.forEach(item -> texts.add(item.asText()));
        return texts;
    }

    private static <T> List<T> list(final JsonNode node, final java.util.function.Function<JsonNode, T> read) {
        final List<T> items = new ArrayList<>();
        node.forEach(item -> items.add(read.apply(item)));
        return items;
    }
}
