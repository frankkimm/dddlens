package de.kimmlingen.dddlens.adapter.out.typescript.angular;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.adapter.out.typescript.ProjectFacts;
import de.kimmlingen.dddlens.adapter.out.typescript.ProjectFacts.ClassFacts;
import de.kimmlingen.dddlens.adapter.out.typescript.ngrx.signals.SignalStoreTechnology;
import de.kimmlingen.dddlens.adapter.out.typescript.ngrx.store.NgRxStoreTechnology;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendComponent;
import de.kimmlingen.dddlens.domain.frontend.FrontendService;
import de.kimmlingen.dddlens.domain.frontend.Route;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import de.kimmlingen.dddlens.domain.frontend.StoreElement;
import de.kimmlingen.dddlens.domain.workspace.HttpWrapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Angular as technology of TypeScript: routes (also loaded on demand and with children), components with selector
 * and template, the component tree, injection through the constructor and {@code inject()}, and the calls of
 * {@code HttpClient} with their addresses, also through helper methods of the class and wrappers named in the
 * workspace. Only what the code shows is read; the analysed code is never run.
 */
public final class AngularTechnology {

    /** Identifier of the technology. */
    public static final String ID = "typescript-angular";

    private static final String CORE = "@angular/core";
    private static final String HTTP_CLIENT = "HttpClient";
    private static final String EVENT_SOURCE = "EventSource";
    private static final String CONSTRUCTOR = "constructor";
    /** The verb of a call of a generated client; its operation names the method. */
    private static final String ANY_VERB = "*";
    private static final String STORE = "Store";
    private static final String DISPATCH = "dispatch";
    private static final Set<String> VERBS = Set.of("get", "post", "put", "patch", "delete", "head", "options");
    private static final Set<String> ROUTER_CALLS = Set.of("provideRouter", "forRoot", "forChild");
    private static final Pattern ELEMENT = Pattern.compile("<([a-zA-Z][a-zA-Z0-9]*(?:-[a-zA-Z0-9]+)+)\\b");
    private static final Pattern TEMPLATE_CALL = Pattern.compile(
        "\\b([A-Za-z_$][\\w$]*)\\s*\\.\\s*([A-Za-z_$][\\w$]*)\\s*\\(");
    private static final int MAX_HELPER_DEPTH = 3;

    /**
     * Tells whether the project is an Angular application.
     *
     * @param facts the facts of the project
     * @return {@code true} if it imports from the core of Angular
     */
    public boolean recognises(final ProjectFacts facts) {
        return facts.imports(CORE);
    }

    /**
     * Reads the frontend.
     *
     * @param name      name of the frontend
     * @param directory the project directory, for templates in their own files
     * @param facts     the facts of the project
     * @param wrappers  classes that wrap HTTP requests
     * @return the frontend
     */
    public FrontendApplication read(final String name, final Path directory, final ProjectFacts facts,
            final List<HttpWrapper> wrappers) {
        final NgRxStoreTechnology store = NgRxStoreTechnology.recognises(facts) ? new NgRxStoreTechnology(facts)
            : null;
        final SignalStoreTechnology signals = SignalStoreTechnology.recognises(facts)
            ? new SignalStoreTechnology(facts) : null;
        final Map<String, String> selectors = new LinkedHashMap<>();
        facts.classes().values().forEach(type -> type.decorator("Component").ifPresent(component -> {
            final String selector = facts.evaluate(argument(component).path("p").path("selector"),
                new ProjectFacts.Scope(type.file(), type, Map.of()));
            if (selector != null) {
                selectors.put(selector, type.name());
            }
        }));
        final Set<String> external = new LinkedHashSet<>();
        final List<FrontendComponent> components = new ArrayList<>();
        final List<FrontendService> services = new ArrayList<>();
        final List<ApiCall> calls = new ArrayList<>();
        for (final ClassFacts type : facts.classes().values()) {
            final Map<String, String> injected = injected(type);
            final Optional<JsonNode> component = type.decorator("Component");
            final boolean injectable = type.decorator("Injectable").isPresent();
            if (component.isEmpty() && !injectable && !injectedAnywhere(facts, type.name())) {
                continue;
            }
            // the requests of generated clients are no use of their own; their callers use the operations
            calls.addAll(apiCalls(facts, type, injected, wrappers).stream().map(call -> facts.generated(type.file())
                ? new ApiCall(call.owner(), call.member(), call.verb(), call.path(), call.unresolved(),
                    call.operation(), call.source(), true) : call).toList());
            final SourceLocation source = new SourceLocation(type.file(), type.facts().path("line").asInt());
            // injecting a service runs its constructor
            final List<String> constructors = injected.values().stream().distinct()
                .filter(service -> !HTTP_CLIENT.equals(service)).map(service -> service + ".constructor").toList();
            final Map<String, List<String>> members = memberCalls(type, injected, argument -> store == null
                ? Optional.empty() : store.actionOf(facts, type.file(), argument));
            if (component.isPresent()) {
                final String template = template(directory, facts, type, component.get());
                final Set<String> componentCalls = new LinkedHashSet<>(constructors);
                members.values().forEach(componentCalls::addAll);
                componentCalls.addAll(templateCalls(template, injected));
                final List<String> children = new ArrayList<>();
                for (final String element : elements(template)) {
                    final String child = selectors.get(element);
                    if (child != null) {
                        children.add(child);
                    } else if (!children.contains(element)) {
                        children.add(element);
                        external.add(element);
                    }
                }
                components.add(new FrontendComponent(type.name(), facts.evaluate(argument(component.get()).path("p")
                    .path("selector"), new ProjectFacts.Scope(type.file(), type, Map.of())), source, false, null,
                    children.stream().distinct().toList(), List.copyOf(new LinkedHashSet<>(injected.values())),
                    List.copyOf(componentCalls)));
            } else {
                final Map<String, List<String>> withConstructor = new LinkedHashMap<>(members);
                final Set<String> constructor = new LinkedHashSet<>(constructors);
                constructor.addAll(withConstructor.getOrDefault(CONSTRUCTOR, List.of()));
                withConstructor.put(CONSTRUCTOR, List.copyOf(constructor));
                services.add(new FrontendService(type.name(), source, List.copyOf(new LinkedHashSet<>(
                    injected.values())), withConstructor));
            }
        }
        external.forEach(selector -> components.add(new FrontendComponent(selector, selector, null, true, null,
            List.of(), List.of(), List.of())));
        final List<StoreElement> elements = new ArrayList<>();
        if (store != null) {
            elements.addAll(store.elements(facts, AngularTechnology::injected));
            calls.addAll(store.calls());
        }
        if (signals != null) {
            elements.addAll(signals.elements());
            calls.addAll(signals.calls());
        }
        return new FrontendApplication(name, ID, routes(facts), components, services, elements, calls,
            facts.missingPackages(), shell(facts));
    }

    /**
     * The components the application starts with: the first argument of {@code bootstrapApplication(…)} and the
     * {@code bootstrap} list of a module.
     */
    private static List<String> shell(final ProjectFacts facts) {
        final Set<String> shell = new LinkedHashSet<>();
        facts.files().forEach((file, fileFacts) -> {
            final List<JsonNode> found = new ArrayList<>();
            ProjectFacts.calls(fileFacts, found::add);
            for (final JsonNode call : found) {
                if ("bootstrapApplication".equals(call.path("f").path("v").asText())
                    && "id".equals(call.path("a").path(0).path("k").asText())) {
                    facts.origin(file, call.path("a").path(0).path("v").asText())
                        .ifPresent(origin -> shell.add(origin.getValue()));
                }
            }
        });
        facts.classes().values().forEach(type -> type.decorator("NgModule").ifPresent(module -> argument(module)
            .path("p").path("bootstrap").path("i").forEach(item -> {
                if ("id".equals(item.path("k").asText())) {
                    shell.add(item.path("v").asText());
                }
            })));
        return List.copyOf(shell);
    }

    /**
     * The members of injected services a template calls, e.g. {@code (click)="runs.retry(app)"}, as
     * {@code Service.member}.
     */
    static List<String> templateCalls(final String template, final Map<String, String> injected) {
        final Set<String> calls = new LinkedHashSet<>();
        final Matcher matcher = TEMPLATE_CALL.matcher(template);
        while (matcher.find()) {
            final String service = injected.get(matcher.group(1));
            if (service != null && !HTTP_CLIENT.equals(service)) {
                calls.add(service + "." + matcher.group(2));
            }
        }
        return List.copyOf(calls);
    }

    /** The first argument of a decorator, an object literal. */
    private static JsonNode argument(final JsonNode decorator) {
        return decorator.path("a").path(0);
    }

    /** Fields and parameters of the constructor that hold injected services, with their type. */
    private static Map<String, String> injected(final ClassFacts type) {
        final Map<String, String> injected = new LinkedHashMap<>();
        for (final JsonNode parameter : type.facts().path("ctor")) {
            if (parameter.path("type").isTextual()) {
                injected.put(parameter.path("name").asText(), simpleType(parameter.path("type").asText()));
            }
        }
        for (final JsonNode member : type.facts().path("members")) {
            final JsonNode init = member.path("init");
            if ("field".equals(member.path("kind").asText()) && "c".equals(init.path("k").asText())
                && "inject".equals(init.path("f").path("v").asText()) && init.path("a").path(0).has("v")) {
                injected.put(member.path("name").asText(), init.path("a").path(0).path("v").asText());
            }
        }
        return injected;
    }

    private static String simpleType(final String type) {
        final int generic = type.indexOf('<');
        return (generic < 0 ? type : type.substring(0, generic)).strip();
    }

    private static boolean injectedAnywhere(final ProjectFacts facts, final String name) {
        return facts.classes().values().stream().anyMatch(other -> injected(other).containsValue(name));
    }

    /**
     * Per member the members of injected services it calls, as {@code Service.member}; the calls of the helper methods
     * of the class count for the member that calls them.
     */
    private static Map<String, List<String>> memberCalls(final ClassFacts type, final Map<String, String> injected,
            final Function<JsonNode, Optional<String>> dispatched) {
        final Map<String, List<String>> direct = new LinkedHashMap<>();
        final Map<String, Set<String>> helpers = new HashMap<>();
        for (final JsonNode member : type.facts().path("members")) {
            final String name = member.path("name").asText();
            final Set<String> found = new LinkedHashSet<>();
            final Set<String> own = new LinkedHashSet<>();
            calls(member).forEach(call -> {
                final JsonNode callee = call.path("f");
                if (!"p".equals(callee.path("k").asText())) {
                    return;
                }
                final JsonNode target = callee.path("o");
                if (isThis(target)) {
                    own.add(callee.path("n").asText());
                } else if ("p".equals(target.path("k").asText()) && isThis(target.path("o"))) {
                    final String field = target.path("n").asText();
                    final String service = injected.get(field);
                    if (STORE.equals(service) && DISPATCH.equals(callee.path("n").asText())) {
                        // an action dispatched to the store of NgRx
                        dispatched.apply(call.path("a").path(0)).ifPresent(action -> found.add(
                            NgRxStoreTechnology.ACTION + action));
                    } else if (service != null && !HTTP_CLIENT.equals(service)) {
                        found.add(service + "." + callee.path("n").asText());
                    } else if (service == null && type.member(field).isPresent()) {
                        // an own field used, e.g. an observable initialised with a request
                        own.add(field);
                    }
                }
            });
            direct.put(name, new ArrayList<>(found));
            helpers.put(name, own);
        }
        final Map<String, List<String>> members = new LinkedHashMap<>();
        direct.forEach((member, found) -> {
            final Set<String> all = new LinkedHashSet<>(found);
            final Set<String> seen = new LinkedHashSet<>(List.of(member));
            final List<String> open = new ArrayList<>(helpers.getOrDefault(member, Set.of()));
            while (!open.isEmpty()) {
                final String helper = open.removeFirst();
                if (seen.add(helper) && direct.containsKey(helper)) {
                    // the own member itself, so that its calls of interfaces count, too
                    all.add(type.name() + "." + helper);
                    all.addAll(direct.get(helper));
                    open.addAll(helpers.getOrDefault(helper, Set.of()));
                }
            }
            members.put(member, List.copyOf(all));
        });
        return members;
    }

    /** The calls of a member: those of a method, or of the initializer of a field, also inside functions. */
    private static List<JsonNode> calls(final JsonNode member) {
        final List<JsonNode> calls = new ArrayList<>();
        if ("method".equals(member.path("kind").asText())) {
            member.path("c").forEach(calls::add);
        } else {
            ProjectFacts.calls(member.path("init"), calls::add);
        }
        return calls;
    }

    private static boolean isThis(final JsonNode expression) {
        return "id".equals(expression.path("k").asText()) && "this".equals(expression.path("v").asText());
    }

    /**
     * The calls of {@code HttpClient} and of wrappers in the members of a class. A member that only passes a
     * parameter on as address is a helper; its calls count for the members that call it with an address.
     */
    private static List<ApiCall> apiCalls(final ProjectFacts facts, final ClassFacts type,
            final Map<String, String> injected, final List<HttpWrapper> wrappers) {
        final Set<String> calledOwn = new LinkedHashSet<>();
        for (final JsonNode member : type.facts().path("members")) {
            calls(member).forEach(call -> {
                if ("p".equals(call.path("f").path("k").asText()) && isThis(call.path("f").path("o"))) {
                    calledOwn.add(call.path("f").path("n").asText());
                }
            });
        }
        final List<ApiCall> calls = new ArrayList<>();
        for (final JsonNode member : type.facts().path("members")) {
            final String name = member.path("name").asText();
            if (member.path("priv").asBoolean() && calledOwn.contains(name)) {
                continue;
            }
            // a wrapper named in the workspace: its callers make the calls
            if (wrappers.stream().anyMatch(wrapper -> wrapper.className().equals(type.name())
                && wrapper.method().equals(name))) {
                continue;
            }
            final List<ApiCall> found = new ArrayList<>();
            collect(facts, type, injected, wrappers, member, name, Map.of(), 0, found);
            final boolean helper = calledOwn.contains(name) && found.stream().allMatch(call -> call.path() == null);
            if (!helper) {
                calls.addAll(found);
            }
        }
        return calls;
    }

    private static void collect(final ProjectFacts facts, final ClassFacts type, final Map<String, String> injected,
            final List<HttpWrapper> wrappers, final JsonNode member, final String top, final Map<String, String> params,
            final int depth, final List<ApiCall> out) {
        final ProjectFacts.Scope scope = new ProjectFacts.Scope(type.file(), type, params);
        for (final JsonNode call : calls(member)) {
            final JsonNode callee = call.path("f");
            if ("new".equals(call.path("k").asText())) {
                // server-sent events: the browser reads them with a GET request
                if (EVENT_SOURCE.equals(callee.path("v").asText())) {
                    add(out, apiCall(facts, type, top, "GET", call.path("a").path(0), scope, new SourceLocation(
                        type.file(), call.path("line").asInt())));
                }
                continue;
            }
            if (!"p".equals(callee.path("k").asText())) {
                continue;
            }
            final String method = callee.path("n").asText();
            final JsonNode target = callee.path("o");
            final SourceLocation at = new SourceLocation(type.file(), call.path("line").asInt());
            if ("p".equals(target.path("k").asText()) && isThis(target.path("o"))) {
                final String service = injected.get(target.path("n").asText());
                if (HTTP_CLIENT.equals(service) && (VERBS.contains(method) || "request".equals(method))) {
                    final boolean request = "request".equals(method);
                    final String verb = request ? facts.evaluate(call.path("a").path(0), scope) : method;
                    for (final JsonNode url : alternatives(call.path("a").path(request ? 1 : 0))) {
                        add(out, apiCall(facts, type, top, verb == null ? "GET" : verb, url, scope, at));
                    }
                    continue;
                }
                for (final HttpWrapper wrapper : wrappers) {
                    if (wrapper.className().equals(service) && wrapper.method().equals(method)) {
                        for (final JsonNode url : alternatives(call.path("a").path(wrapper.urlArgument()))) {
                            add(out, apiCall(facts, type, top, wrapper.verb(), url, scope, at));
                        }
                    }
                }
                // a generated client: its methods are named after the operations of the specification
                if (service != null && !facts.generated(type.file()) && facts.generatedClient(type.file(), service)) {
                    add(out, new ApiCall(type.name(), top, ANY_VERB, null, null, method, at, false));
                }
            } else if (isThis(target) && depth < MAX_HELPER_DEPTH) {
                final Optional<JsonNode> helper = type.member(method).filter(found -> "method".equals(found.path(
                    "kind").asText()));
                if (helper.isPresent()) {
                    final Map<String, String> bound = new HashMap<>();
                    final JsonNode names = helper.get().path("ps");
                    for (int index = 0; index < names.size(); index++) {
                        bound.put(names.get(index).asText(), facts.evaluate(call.path("a").path(index), scope));
                    }
                    collect(facts, type, injected, wrappers, helper.get(), top, bound, depth + 1, out);
                }
            }
        }
    }

    /** The addresses an argument can have: both branches of a condition, otherwise the argument itself. */
    private static List<JsonNode> alternatives(final JsonNode url) {
        if (!"if".equals(url.path("k").asText())) {
            return List.of(url);
        }
        final List<JsonNode> all = new ArrayList<>(alternatives(url.path("t")));
        all.addAll(alternatives(url.path("f")));
        return all;
    }

    /** Adds a call unless the member makes the same call already, e.g. in another branch. */
    private static void add(final List<ApiCall> out, final ApiCall call) {
        final boolean known = out.stream().anyMatch(other -> other.member().equals(call.member())
            && other.verb().equals(call.verb()) && Objects.equals(other.path(), call.path())
            && Objects.equals(other.unresolved(), call.unresolved()));
        if (!known) {
            out.add(call);
        }
    }

    private static ApiCall apiCall(final ProjectFacts facts, final ClassFacts type, final String member,
            final String verb, final JsonNode url, final ProjectFacts.Scope scope, final SourceLocation at) {
        final String path = facts.evaluate(url, scope);
        if (path == null || path.startsWith(ProjectFacts.PLACEHOLDER)) {
            return new ApiCall(type.name(), member, verb.toUpperCase(Locale.ROOT), null,
                "the address is not known from the code: " + text(url), null, at, false);
        }
        return new ApiCall(type.name(), member, verb.toUpperCase(Locale.ROOT), path, null, null, at, false);
    }

    private static String text(final JsonNode expression) {
        if (expression.has("x")) {
            return expression.path("x").asText();
        }
        if (expression.has("v")) {
            return expression.path("v").asText();
        }
        return expression.path("k").asText("?");
    }

    /** The text of the template of a component, inline or from its file. */
    private static String template(final Path directory, final ProjectFacts facts, final ClassFacts type,
            final JsonNode component) {
        final JsonNode properties = argument(component).path("p");
        final ProjectFacts.Scope scope = new ProjectFacts.Scope(type.file(), type, Map.of());
        if (properties.has("template")) {
            final String inline = facts.evaluate(properties.path("template"), scope);
            return inline == null ? "" : inline;
        }
        final String file = facts.evaluate(properties.path("templateUrl"), scope);
        if (file == null) {
            return "";
        }
        final int slash = type.file().lastIndexOf('/');
        final Path path = directory.resolve(slash < 0 ? file : type.file().substring(0, slash + 1) + file).normalize();
        try {
            return path.startsWith(directory) && Files.isRegularFile(path)
                ? Files.readString(path, StandardCharsets.UTF_8) : "";
        } catch (final IOException e) {
            return "";
        }
    }

    /** The custom elements of a template: names with a hyphen, as Angular selectors have them. */
    static List<String> elements(final String template) {
        final List<String> elements = new ArrayList<>();
        final Matcher matcher = ELEMENT.matcher(template);
        while (matcher.find()) {
            if (!elements.contains(matcher.group(1))) {
                elements.add(matcher.group(1));
            }
        }
        return elements;
    }

    /** The routes: the arrays the router is given, with children and routes loaded on demand. */
    private static List<Route> routes(final ProjectFacts facts) {
        final List<Route> routes = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        facts.files().forEach((file, fileFacts) -> {
            final List<JsonNode> calls = new ArrayList<>();
            ProjectFacts.calls(fileFacts, calls::add);
            for (final JsonNode call : calls) {
                final JsonNode callee = call.path("f");
                final String name = "p".equals(callee.path("k").asText()) ? callee.path("n").asText()
                    : callee.path("v").asText();
                if (ROUTER_CALLS.contains(name) && "id".equals(call.path("a").path(0).path("k").asText())) {
                    final String constant = call.path("a").path(0).path("v").asText();
                    facts.origin(file, constant).ifPresent(origin -> {
                        if (seen.add(origin.getKey() + "#" + origin.getValue())) {
                            facts.constant(origin.getKey(), origin.getValue()).ifPresent(array -> routes.addAll(
                                routes(facts, origin.getKey(), array, "", 0)));
                        }
                    });
                }
            }
        });
        return routes;
    }

    private static List<Route> routes(final ProjectFacts facts, final String file, final JsonNode array,
            final String parent, final int depth) {
        final List<Route> routes = new ArrayList<>();
        if (!"a".equals(array.path("k").asText()) || depth > MAX_HELPER_DEPTH) {
            return routes;
        }
        final ProjectFacts.Scope scope = new ProjectFacts.Scope(file, null, Map.of());
        for (final JsonNode item : array.path("i")) {
            // routes of another constant spread into this one, e.g. ...ownerRoutes imported from a file of a feature
            if ("sp".equals(item.path("k").asText()) && "id".equals(item.path("e").path("k").asText())) {
                facts.origin(file, item.path("e").path("v").asText()).ifPresent(origin -> facts.constant(
                    origin.getKey(), origin.getValue()).ifPresent(spread -> routes.addAll(routes(facts,
                        origin.getKey(), spread, parent, depth + 1))));
                continue;
            }
            final JsonNode route = item.path("p");
            if (!"o".equals(item.path("k").asText())) {
                continue;
            }
            final String own = facts.evaluate(route.path("path"), scope);
            final String path = join(parent, own == null ? "" : own);
            String component = route.path("component").path("v").asText(null);
            boolean lazy = false;
            final List<Route> children = new ArrayList<>(routes(facts, file, route.path("children"), path, depth + 1));
            final Optional<Map.Entry<String, String>> loaded = lazyTarget(facts, file, route.path("loadComponent"));
            if (loaded.isPresent()) {
                component = loaded.get().getValue();
                lazy = true;
            }
            final Optional<Map.Entry<String, String>> loadedChildren = lazyTarget(facts, file,
                route.path("loadChildren"));
            if (loadedChildren.isPresent()) {
                lazy = true;
                facts.constant(loadedChildren.get().getKey(), loadedChildren.get().getValue()).ifPresent(nested ->
                    children.addAll(routes(facts, loadedChildren.get().getKey(), nested, path, depth + 1)));
            }
            final String redirect = facts.evaluate(route.path("redirectTo"), scope);
            routes.add(new Route(path, component, redirect, lazy, children, new SourceLocation(file,
                0)));
        }
        return routes;
    }

    /** The file and name a function {@code () => import('./x').then(m => m.Name)} loads. */
    private static Optional<Map.Entry<String, String>> lazyTarget(final ProjectFacts facts, final String file,
            final JsonNode loader) {
        if (!"fn".equals(loader.path("k").asText())) {
            return Optional.empty();
        }
        final JsonNode call = loader.path("r");
        if (!"c".equals(call.path("k").asText()) || !"then".equals(call.path("f").path("n").asText())) {
            return Optional.empty();
        }
        final JsonNode imported = call.path("f").path("o");
        final JsonNode pick = call.path("a").path(0).path("r");
        if (!"import".equals(imported.path("k").asText()) || !"p".equals(pick.path("k").asText())) {
            return Optional.empty();
        }
        return facts.resolveModule(file, imported.path("v").asText()).map(target -> Map.entry(target,
            pick.path("n").asText()));
    }

    private static String join(final String parent, final String own) {
        if (parent.isEmpty()) {
            return own;
        }
        return own.isEmpty() ? parent : parent + "/" + own;
    }
}
