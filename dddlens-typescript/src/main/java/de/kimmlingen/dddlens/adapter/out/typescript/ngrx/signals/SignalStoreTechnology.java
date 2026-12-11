package de.kimmlingen.dddlens.adapter.out.typescript.ngrx.signals;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.adapter.out.typescript.ProjectFacts;
import de.kimmlingen.dddlens.adapter.out.typescript.ngrx.store.NgRxStoreTechnology;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import de.kimmlingen.dddlens.domain.frontend.StoreElement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * NgRx SignalStore as technology of TypeScript: the methods of {@code withMethods} of a {@code signalStore}, plain or
 * made with {@code rxMethod}, with the members of the services they call – injected as defaults of the parameters or
 * as local constants – and their own requests of {@code HttpClient}. Components inject the store and call its
 * methods; the technology of the framework reads that as for any service.
 */
public final class SignalStoreTechnology {

    /** Identifier of the technology. */
    public static final String ID = "typescript-ngrx-signals";

    /** The module of NgRx SignalStore. */
    public static final String MODULE = "@ngrx/signals";

    private static final String HTTP_CLIENT = "HttpClient";
    private static final Set<String> VERBS = Set.of("get", "post", "put", "patch", "delete", "head", "options");

    private final List<StoreElement> elements = new ArrayList<>();
    private final List<ApiCall> calls = new ArrayList<>();

    /**
     * Reads the stores of a project.
     *
     * @param facts the facts of the project
     */
    public SignalStoreTechnology(final ProjectFacts facts) {
        facts.files().forEach((file, fileFacts) -> {
            for (final JsonNode constant : fileFacts.path("consts")) {
                final JsonNode init = constant.path("e");
                if (!"signalStore".equals(init.path("f").path("v").asText())) {
                    continue;
                }
                final String store = constant.path("name").asText();
                for (final JsonNode feature : init.path("a")) {
                    if ("withMethods".equals(feature.path("f").path("v").asText())) {
                        methods(facts, file, store, feature.path("a").path(0));
                    }
                }
            }
        });
    }

    /**
     * Tells whether the project uses NgRx SignalStore.
     *
     * @param facts the facts of the project
     * @return {@code true} if it imports from it
     */
    public static boolean recognises(final ProjectFacts facts) {
        return facts.imports(MODULE);
    }

    /**
     * Returns the methods of the stores.
     *
     * @return one element per method, named {@code Store.method}
     */
    public List<StoreElement> elements() {
        return List.copyOf(elements);
    }

    /**
     * Returns the requests of {@code HttpClient} in the methods of the stores.
     *
     * @return the calls, owned by the store
     */
    public List<ApiCall> calls() {
        // a call nested in a returned expression is visited more than once
        return calls.stream().distinct().toList();
    }

    private void methods(final ProjectFacts facts, final String file, final String store, final JsonNode function) {
        final Map<String, String> injected = NgRxStoreTechnology.injectedParameters(function);
        final String storeParameter = function.path("ps").path(0).asText(null);
        final JsonNode result = function.path("r");
        if (!"o".equals(result.path("k").asText())) {
            return;
        }
        final ProjectFacts.Scope scope = new ProjectFacts.Scope(file, null, Map.of());
        result.path("p").fields().forEachRemaining(property -> {
            final String method = property.getKey();
            final String name = store + "." + method;
            final Set<String> used = new LinkedHashSet<>();
            final List<JsonNode> found = new ArrayList<>();
            ProjectFacts.calls(property.getValue(), found::add);
            int line = 0;
            for (final JsonNode call : found) {
                line = line == 0 ? call.path("line").asInt() : line;
                final JsonNode callee = call.path("f");
                if (!"p".equals(callee.path("k").asText()) || !"id".equals(callee.path("o").path("k").asText())) {
                    continue;
                }
                final String owner = callee.path("o").path("v").asText();
                final String member = callee.path("n").asText();
                if (owner.equals(storeParameter)) {
                    used.add(store + "." + member);
                } else if (HTTP_CLIENT.equals(injected.get(owner)) && VERBS.contains(member)) {
                    final String path = facts.evaluate(call.path("a").path(0), scope);
                    final SourceLocation at = new SourceLocation(file, call.path("line").asInt());
                    calls.add(path == null || path.startsWith(ProjectFacts.PLACEHOLDER)
                        ? new ApiCall(store, method, member.toUpperCase(Locale.ROOT), null,
                            "the address is not known from the code", null, at, false)
                        : new ApiCall(store, method, member.toUpperCase(Locale.ROOT), path, null, null, at, false));
                } else if (injected.containsKey(owner)) {
                    used.add(injected.get(owner) + "." + member);
                    NgRxStoreTechnology.generatedCall(facts, file, call, injected, store, method)
                        .ifPresent(calls::add);
                }
            }
            elements.add(new StoreElement(StoreElement.Kind.METHOD, name, new SourceLocation(file, line),
                List.of(), List.copyOf(used)));
        });
    }
}
