package de.kimmlingen.dddlens.adapter.out.typescript.ngrx.store;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.adapter.out.typescript.ProjectFacts;
import de.kimmlingen.dddlens.adapter.out.typescript.ProjectFacts.ClassFacts;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import de.kimmlingen.dddlens.domain.frontend.StoreElement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * NgRx Store as technology of TypeScript: actions made with {@code createAction} and {@code createActionGroup}, the
 * effects made with {@code createEffect} – as fields of a class or as functional constants – with the actions of
 * {@code ofType} that trigger them and the members of services they call. The dispatching of an action is read by
 * the technology of the framework with {@link #actionOf}.
 */
public final class NgRxStoreTechnology {

    /** Identifier of the technology. */
    public static final String ID = "typescript-ngrx-store";

    /** The module of NgRx Store. */
    public static final String MODULE = "@ngrx/store";

    /** Prefix of a call that dispatches an action, followed by its type. */
    public static final String ACTION = "action:";

    private final Map<String, Action> actions = new LinkedHashMap<>();
    private final List<ApiCall> apiCalls = new ArrayList<>();

    /**
     * An action.
     *
     * @param type   its type, e.g. {@code [Orders] Load}
     * @param source where it is made
     */
    private record Action(String type, SourceLocation source) {
    }

    /**
     * Reads the actions of a project.
     *
     * @param facts the facts of the project
     */
    public NgRxStoreTechnology(final ProjectFacts facts) {
        facts.files().forEach((file, fileFacts) -> {
            for (final JsonNode constant : fileFacts.path("consts")) {
                final JsonNode init = constant.path("e");
                final String callee = init.path("f").path("v").asText();
                final SourceLocation at = new SourceLocation(file, constant.path("line").asInt());
                final ProjectFacts.Scope scope = new ProjectFacts.Scope(file, null, Map.of());
                if ("createAction".equals(callee)) {
                    final String type = facts.evaluate(init.path("a").path(0), scope);
                    if (type != null) {
                        actions.put(file + "#" + constant.path("name").asText(), new Action(type, at));
                    }
                } else if ("createActionGroup".equals(callee)) {
                    final JsonNode group = init.path("a").path(0).path("p");
                    final String source = facts.evaluate(group.path("source"), scope);
                    group.path("events").path("p").fieldNames().forEachRemaining(event -> actions.put(file + "#"
                        + constant.path("name").asText() + "." + camelCase(event), new Action("[" + source + "] "
                            + event, at)));
                }
            }
        });
    }

    /**
     * Tells whether the project uses NgRx Store.
     *
     * @param facts the facts of the project
     * @return {@code true} if it imports from it
     */
    public static boolean recognises(final ProjectFacts facts) {
        return facts.imports(MODULE);
    }

    /**
     * The type of the action an expression makes or names, e.g. {@code loadOrders({ id })},
     * {@code OrdersActions.loadOrders()} or {@code loadOrders}.
     *
     * @param facts      the facts of the project
     * @param file       the file of the expression
     * @param expression the expression
     * @return the type of the action, if it is one of the project
     */
    public Optional<String> actionOf(final ProjectFacts facts, final String file, final JsonNode expression) {
        final JsonNode named = "c".equals(expression.path("k").asText()) ? expression.path("f") : expression;
        if ("id".equals(named.path("k").asText())) {
            return facts.origin(file, named.path("v").asText()).map(origin -> actions.get(origin.getKey() + "#"
                + origin.getValue())).map(Action::type);
        }
        if ("p".equals(named.path("k").asText()) && "id".equals(named.path("o").path("k").asText())) {
            return facts.origin(file, named.path("o").path("v").asText()).map(origin -> actions.get(origin.getKey()
                + "#" + origin.getValue() + "." + named.path("n").asText())).map(Action::type);
        }
        return Optional.empty();
    }

    /**
     * Reads the actions and effects.
     *
     * @param facts    the facts of the project
     * @param injected the injected services of a class, by field
     * @return the store elements: actions, then effects
     */
    public List<StoreElement> elements(final ProjectFacts facts,
            final Function<ClassFacts, Map<String, String>> injected) {
        final List<StoreElement> elements = new ArrayList<>();
        actions.values().stream().map(Action::type).distinct().forEach(type -> elements.add(new StoreElement(
            StoreElement.Kind.ACTION, type, actions.values().stream().filter(action -> action.type().equals(type))
                .findFirst().orElseThrow().source(), List.of(), List.of())));
        for (final ClassFacts type : facts.classes().values()) {
            final Map<String, String> services = injected.apply(type);
            for (final JsonNode member : type.facts().path("members")) {
                if ("field".equals(member.path("kind").asText())
                    && "createEffect".equals(member.path("init").path("f").path("v").asText())) {
                    final String name = type.name() + "." + member.path("name").asText();
                    final Set<String> calls = new LinkedHashSet<>(List.of(name));
                    ProjectFacts.calls(member.path("init"), call -> serviceCall(call, services::get)
                        .ifPresent(calls::add));
                    elements.add(new StoreElement(StoreElement.Kind.EFFECT, name, new SourceLocation(type.file(),
                        member.path("line").asInt()), triggers(facts, type.file(), member.path("init")),
                        List.copyOf(calls)));
                }
            }
        }
        facts.files().forEach((file, fileFacts) -> {
            for (final JsonNode constant : fileFacts.path("consts")) {
                final JsonNode init = constant.path("e");
                if (!"createEffect".equals(init.path("f").path("v").asText())) {
                    continue;
                }
                final Map<String, String> parameters = injectedParameters(init.path("a").path(0));
                final String name = constant.path("name").asText();
                // the effect itself, so that the calls of generated clients it makes count when it runs
                final Set<String> calls = new LinkedHashSet<>(List.of(name + "." + name));
                ProjectFacts.calls(init, call -> {
                    parameterCall(call, parameters).ifPresent(calls::add);
                    generatedCall(facts, file, call, parameters, name, name).ifPresent(apiCalls::add);
                });
                elements.add(new StoreElement(StoreElement.Kind.EFFECT, name, new SourceLocation(file,
                    constant.path("line").asInt()), triggers(facts, file, init), List.copyOf(calls)));
            }
        });
        return elements;
    }

    /**
     * Returns the calls of generated clients the functional effects make; {@link #elements} reads them.
     *
     * @return the calls, owned by the effect
     */
    public List<ApiCall> calls() {
        // a call nested in a returned expression is visited more than once
        return apiCalls.stream().distinct().toList();
    }

    /**
     * A call {@code parameter.operation(…)} of a generated client injected as parameter or local constant: a call of
     * the operation of that name.
     *
     * @param facts      the facts of the project
     * @param file       the file of the call
     * @param call       the call
     * @param parameters the injected parameters with their type
     * @param owner      the owner of the call, e.g. the effect or the store
     * @param member     the member that makes it
     * @return the call of the operation, if the parameter is a generated client
     */
    public static Optional<ApiCall> generatedCall(final ProjectFacts facts, final String file, final JsonNode call,
            final Map<String, String> parameters, final String owner, final String member) {
        final JsonNode callee = call.path("f");
        if (!"p".equals(callee.path("k").asText()) || !"id".equals(callee.path("o").path("k").asText())) {
            return Optional.empty();
        }
        final String service = parameters.get(callee.path("o").path("v").asText());
        if (service == null || !facts.generatedClient(file, service)) {
            return Optional.empty();
        }
        return Optional.of(new ApiCall(owner, member, "*", null, null, callee.path("n").asText(),
            new SourceLocation(file, call.path("line").asInt()), false));
    }

    /** The types of the actions of the {@code ofType} calls in an effect. */
    private List<String> triggers(final ProjectFacts facts, final String file, final JsonNode effect) {
        final Set<String> triggers = new LinkedHashSet<>();
        ProjectFacts.calls(effect, call -> {
            if ("ofType".equals(call.path("f").path("v").asText())) {
                call.path("a").forEach(argument -> actionOf(facts, file, argument)
                    .ifPresent(triggers::add));
            }
        });
        return List.copyOf(triggers);
    }

    /** A call {@code this.service.member(…)} of an injected service, as {@code Service.member}. */
    private static Optional<String> serviceCall(final JsonNode call, final Function<String, String> services) {
        final JsonNode callee = call.path("f");
        final JsonNode target = callee.path("o");
        if ("p".equals(callee.path("k").asText()) && "p".equals(target.path("k").asText())
            && "this".equals(target.path("o").path("v").asText())) {
            final String service = services.apply(target.path("n").asText());
            if (service != null) {
                return Optional.of(service + "." + callee.path("n").asText());
            }
        }
        return Optional.empty();
    }

    /** A call {@code parameter.member(…)} of a parameter injected by default, as {@code Service.member}. */
    static Optional<String> parameterCall(final JsonNode call, final Map<String, String> parameters) {
        final JsonNode callee = call.path("f");
        if ("p".equals(callee.path("k").asText()) && "id".equals(callee.path("o").path("k").asText())) {
            final String service = parameters.get(callee.path("o").path("v").asText());
            if (service != null) {
                return Optional.of(service + "." + callee.path("n").asText());
            }
        }
        return Optional.empty();
    }

    /**
     * The parameters and local constants of a function that are injected, e.g. {@code api = inject(OrdersApi)} or
     * {@code const api = inject(OrdersApi)}, with their type.
     *
     * @param function the function
     * @return the type by name
     */
    public static Map<String, String> injectedParameters(final JsonNode function) {
        final Map<String, String> injected = new LinkedHashMap<>();
        final JsonNode names = function.path("ps");
        for (int index = 0; index < names.size(); index++) {
            final String name = names.get(index).asText();
            injectedType(function.path("pd").path(index)).ifPresent(type -> injected.put(name, type));
        }
        for (final JsonNode local : function.path("l")) {
            injectedType(local.path("e")).ifPresent(type -> injected.put(local.path("name").asText(), type));
        }
        return injected;
    }

    private static Optional<String> injectedType(final JsonNode expression) {
        if ("c".equals(expression.path("k").asText()) && "inject".equals(expression.path("f").path("v").asText())
            && expression.path("a").path(0).has("v")) {
            return Optional.of(expression.path("a").path(0).path("v").asText());
        }
        return Optional.empty();
    }

    /** {@code Load Orders Success} as {@code loadOrdersSuccess}, as {@code createActionGroup} names its members. */
    static String camelCase(final String event) {
        final StringBuilder out = new StringBuilder();
        for (final String word : event.trim().split("[^A-Za-z0-9]+")) {
            if (word.isEmpty()) {
                continue;
            }
            out.append(out.isEmpty() ? word.substring(0, 1).toLowerCase(Locale.ROOT)
                : word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return out.toString();
    }
}
