package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.adapter.out.render.picture.Box;
import de.kimmlingen.dddlens.adapter.out.render.picture.ClassDiagram;
import de.kimmlingen.dddlens.adapter.out.render.picture.Edge;
import de.kimmlingen.dddlens.adapter.out.render.picture.Frame;
import de.kimmlingen.dddlens.adapter.out.render.picture.Item;
import de.kimmlingen.dddlens.adapter.out.render.picture.Layout;
import de.kimmlingen.dddlens.adapter.out.render.picture.NomnomlWriter;
import de.kimmlingen.dddlens.adapter.out.render.picture.PlantUmlWriter;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendComponent;
import de.kimmlingen.dddlens.domain.frontend.FrontendReach;
import de.kimmlingen.dddlens.domain.frontend.FrontendService;
import de.kimmlingen.dddlens.domain.frontend.Route;
import de.kimmlingen.dddlens.domain.frontend.StoreElement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The diagrams of a frontend in the picture model: per route its components, the services and store elements they
 * use, the operations of the calls they reach and the endpoints of the backends; per frontend its routes,
 * components, services and stores and the backends the services call, with the number of operations.
 */
final class FrontendDiagrams {

    private static final String ROUTE = "CT";
    private static final String COMPONENT = "AM";
    private static final String SERVICE = "AS";
    private static final String STORE = "RM";
    private static final String OPERATION = "JK";
    private static final String ENDPOINT = "AD";
    private static final String FRAME = "ND";
    private static final String ACTION = "action:";

    private final NomnomlWriter nomnoml = new NomnomlWriter();
    private final PlantUmlWriter plantUml = new PlantUmlWriter();

    /**
     * A diagram as texts.
     *
     * @param name     the base name of its files
     * @param title    the title
     * @param nomnomlText  the nomnoml text
     * @param plantUmlText the PlantUML text
     * @param links        per text of a box the base name of the diagram it leads to
     */
    record Texts(String name, String title, String nomnomlText, String plantUmlText, Map<String, String> links) {
    }

    /**
     * Makes the diagrams of a frontend.
     *
     * @param frontend the frontend, read and matched
     * @return the overview of the frontend, then one diagram per route that shows something
     */
    List<Texts> diagrams(final AnalysedFrontend frontend) {
        final List<Texts> diagrams = new ArrayList<>();
        if (!frontend.read()) {
            return diagrams;
        }
        final String overview = overviewName(frontend.name());
        final Map<String, String> routes = new LinkedHashMap<>();
        for (final Route route : frontend.frontend().allRoutes()) {
            if (route.component() != null) {
                routes.put("/" + route.path(), routeName(frontend.name(), route));
            }
        }
        diagrams.add(texts(overview, frontend.name(), overview(frontend), routes));
        for (final Route route : frontend.frontend().allRoutes()) {
            if (route.component() != null) {
                diagrams.add(texts(routeName(frontend.name(), route), frontend.name() + " /" + route.path(),
                    route(frontend, route), Map.of(frontend.name(), overview)));
            }
        }
        return diagrams;
    }

    /**
     * The base name of the files of the overview of a frontend.
     *
     * @param frontend the name of the frontend
     * @return the base name
     */
    static String overviewName(final String frontend) {
        return "frontend-" + fileName(frontend);
    }

    /**
     * The base name of the files of the diagram of a route.
     *
     * @param frontend the name of the frontend
     * @param route    the route
     * @return the base name
     */
    static String routeName(final String frontend, final Route route) {
        return "route-" + fileName(frontend) + "-" + fileName(route.id());
    }

    private Texts texts(final String name, final String title, final ClassDiagram diagram,
            final Map<String, String> links) {
        final ClassDiagram titled = diagram.completed(title, "", null);
        return new Texts(name, title, nomnoml.write(titled), plantUml.write(titled), links);
    }

    /**
     * The whole frontend: its routes with the number of operations each reaches, the components they show and
     * contain, the services and stores the components use and the backends the services call, with the number of
     * operations per service and backend.
     */
    private static ClassDiagram overview(final AnalysedFrontend frontend) {
        final FrontendApplication read = frontend.frontend();
        final FrontendReach reach = new FrontendReach();
        final Map<String, String> ids = new LinkedHashMap<>();
        final List<Item> inner = new ArrayList<>();
        final List<Item> edges = new ArrayList<>();
        for (final Route route : read.allRoutes()) {
            if (route.component() == null || ids.containsKey("route:" + route.id())) {
                continue;
            }
            final Set<String> operations = new LinkedHashSet<>();
            reach.reach(read, route).calls().forEach(call -> target(frontend, call)
                .ifPresent(target -> operations.add(target.operation().id())));
            inner.add(new Box(id(ids, "route:" + route.id()), "/" + route.path(), ROUTE, "Route",
                List.of(List.of(count(operations.size()))), null, null));
        }
        // own components only; external ones come from libraries and say nothing about the frontend
        // a name gets one box, even if the frontend names it twice, e.g. as service and as store
        read.components().stream().filter(component -> !component.external())
            .filter(component -> !ids.containsKey(component.name())).forEach(component -> inner.add(
                new Box(id(ids, component.name()), component.name(), COMPONENT, "Component", List.of(), null, null)));
        final Set<String> stores = new LinkedHashSet<>();
        read.store().forEach(element -> stores.add(owner(element.name())));
        read.services().stream().filter(service -> !ids.containsKey(service.name())).forEach(service -> inner.add(
            new Box(id(ids, service.name()), service.name(), stores.contains(service.name()) ? STORE : SERVICE,
                stores.contains(service.name()) ? "Store" : "FrontendService", List.of(), null, null)));
        for (final Route route : read.allRoutes()) {
            if (route.component() != null && ids.containsKey(route.component())) {
                edges.add(new Edge(ids.get("route:" + route.id()), ids.get(route.component()), Edge.Kind.CALLS, ""));
            }
        }
        for (final FrontendComponent component : read.components()) {
            if (component.external()) {
                continue;
            }
            component.children().stream().filter(ids::containsKey).filter(child -> !child.equals(component.name()))
                .distinct().forEach(child -> edges.add(new Edge(ids.get(component.name()), ids.get(child),
                    Edge.Kind.CONTAINS, "")));
            component.injected().stream().filter(ids::containsKey).distinct().forEach(service -> edges.add(
                new Edge(ids.get(component.name()), ids.get(service), Edge.Kind.CALLS, "")));
        }
        for (final FrontendService service : read.services()) {
            service.injected().stream().filter(ids::containsKey).filter(other -> !other.equals(service.name()))
                .distinct().forEach(other -> edges.add(new Edge(ids.get(service.name()), ids.get(other),
                    Edge.Kind.CALLS, "")));
        }
        final Map<String, Map<String, Set<String>>> byService = new LinkedHashMap<>();
        for (final ApiCall call : read.calls()) {
            if (!call.generated()) {
                target(frontend, call).ifPresent(target -> byService.computeIfAbsent(call.owner(),
                    owner -> new LinkedHashMap<>()).computeIfAbsent(target.application(),
                        application -> new LinkedHashSet<>()).add(target.operation().id()));
            }
        }
        final Map<String, Box> backends = new LinkedHashMap<>();
        byService.forEach((owner, perBackend) -> perBackend.forEach((application, used) -> {
            final Box backend = backends.computeIfAbsent(application, name -> new Box("b" + backends.size(),
                name, FRAME, "Application", List.of(List.of("backend")), null, null));
            if (!ids.containsKey(owner)) {
                inner.add(new Box(id(ids, owner), owner, SERVICE, "FrontendService", List.of(), null, null));
            }
            edges.add(new Edge(ids.get(owner), backend.id(), Edge.Kind.CALLS, count(used.size())));
        }));
        final List<Item> items = new ArrayList<>();
        items.add(new Frame("f", frontend.name(), FRAME, "Frontend", inner));
        items.addAll(backends.values());
        items.addAll(edges.stream().distinct().toList());
        return new ClassDiagram(ClassDiagram.Family.FRONTEND, Layout.DOWN, items);
    }

    /**
     * The name of an endpoint: class and method, only the class if the routes are registered in the constructor,
     * which has no name a reader knows.
     */
    static String endpointName(final String adapter, final String method) {
        return method == null || method.startsWith("<") ? adapter : adapter + "." + method;
    }

    /** The name of a member without the trailing {@code $} that marks observables and signals by convention. */
    static String memberName(final String member) {
        return member.endsWith("$") && member.length() > 1 ? member.substring(0, member.length() - 1) : member;
    }

    private static String count(final int operations) {
        return operations + (operations == 1 ? " operation" : " operations");
    }

    /** A route: its components, services and store elements, the operations of its calls and their endpoints. */
    private static ClassDiagram route(final AnalysedFrontend frontend, final Route route) {
        final FrontendApplication read = frontend.frontend();
        final FrontendReach.Reached reached = new FrontendReach().reach(read, route);
        final Map<String, String> ids = new LinkedHashMap<>();
        final List<Item> inner = new ArrayList<>();
        final List<Item> edges = new ArrayList<>();
        final String routeId = id(ids, "route:" + route.id());
        // boxes with a name PlantUML could misread are written with a compartment only
        inner.add(new Box(routeId, "/" + route.path(), ROUTE, "Route", List.of(List.of(route.component())), null,
            null));
        for (final String component : reached.components()) {
            final boolean external = read.component(component).map(found -> found.external()).orElse(true);
            inner.add(new Box(id(ids, component), component, COMPONENT, "Component", external
                ? List.of(List.of("external")) : List.of(), null, null));
        }
        if (route.component() != null) {
            edges.add(new Edge(routeId, ids.get(route.component()), Edge.Kind.CALLS, ""));
        }
        for (final String component : reached.components()) {
            read.component(component).ifPresent(found -> found.children().stream().filter(ids::containsKey)
                .forEach(child -> edges.add(new Edge(ids.get(component), ids.get(child), Edge.Kind.CONTAINS, ""))));
        }
        final Set<String> owners = new LinkedHashSet<>();
        reached.calls().stream().filter(call -> !call.generated()).forEach(call -> owners.add(call.owner()));
        for (final String owner : owners) {
            if (!ids.containsKey(owner)) {
                final boolean store = read.store().stream().anyMatch(element -> element.name().equals(owner)
                    || element.name().startsWith(owner + "."));
                inner.add(new Box(id(ids, owner), owner, store ? STORE : SERVICE, store ? "Store" : "FrontendService",
                    List.of(), null, null));
            }
        }
        for (final String component : reached.components()) {
            read.component(component).ifPresent(found -> found.calls().stream().map(FrontendDiagrams::owner)
                .filter(ids::containsKey).filter(owner -> !owner.equals(component)).distinct()
                .forEach(owner -> edges.add(new Edge(ids.get(component), ids.get(owner), Edge.Kind.CALLS, ""))));
            // an action the component dispatches, to the effects it triggers and the services these call
            read.component(component).ifPresent(found -> found.calls().stream().filter(call -> call.startsWith(
                ACTION)).map(call -> call.substring(ACTION.length())).forEach(action -> read.store().stream()
                    .filter(element -> element.kind() == StoreElement.Kind.EFFECT && element.triggers()
                        .contains(action)).forEach(effect -> {
                            final String owner = owner(effect.name());
                            if (!ids.containsKey(owner)) {
                                inner.add(new Box(id(ids, owner), owner, STORE, "Store", List.of(), null, null));
                            }
                            edges.add(new Edge(ids.get(component), ids.get(owner), Edge.Kind.CALLS, action));
                            effect.calls().stream().map(FrontendDiagrams::owner).filter(ids::containsKey)
                                .filter(service -> !service.equals(owner)).forEach(service -> edges.add(new Edge(
                                    ids.get(owner), ids.get(service), Edge.Kind.CALLS, "")));
                        })));
        }
        final Map<String, List<Item>> backends = new LinkedHashMap<>();
        for (final ApiCall call : reached.calls()) {
            final ApiMatch.CallTarget target = target(frontend, call).orElse(null);
            if (target == null) {
                continue;
            }
            final String operation = "op:" + target.operation().id();
            if (!ids.containsKey(operation)) {
                backends.computeIfAbsent(target.application(), application -> new ArrayList<>()).add(new Box(
                    id(ids, operation), target.operation().verb() + " " + target.operation().path(), OPERATION,
                    "Operation", List.of(List.of(target.operation().id())), null, null));
                if (target.endpoint() != null) {
                    final String endpoint = "ep:" + target.endpoint().adapter() + "." + target.endpoint().method();
                    if (!ids.containsKey(endpoint)) {
                        backends.get(target.application()).add(new Box(id(ids, endpoint),
                            endpointName(target.endpoint().adapterName(), target.endpoint().method()), ENDPOINT,
                            "Endpoint", List.of(), null, null));
                    }
                    edges.add(new Edge(ids.get(operation), ids.get(endpoint), Edge.Kind.CALLS, ""));
                }
            }
            edges.add(new Edge(ids.get(call.owner()), ids.get(operation), Edge.Kind.CALLS, memberName(call.member())));
        }
        final List<Item> items = new ArrayList<>();
        items.add(new Frame("f", frontend.name(), FRAME, "Frontend", inner));
        int index = 0;
        for (final Map.Entry<String, List<Item>> backend : backends.entrySet()) {
            items.add(new Frame("b" + index++, backend.getKey(), FRAME, "Application", backend.getValue()));
        }
        items.addAll(edges.stream().distinct().toList());
        return new ClassDiagram(ClassDiagram.Family.FRONTEND, Layout.DOWN, items);
    }

    private static Optional<ApiMatch.CallTarget> target(final AnalysedFrontend frontend,
            final ApiCall call) {
        return frontend.match().calls().stream().filter(target -> target.call().equals(call)
            && target.operation() != null && target.application() != null).findFirst();
    }

    private static String owner(final String call) {
        final int dot = call.indexOf('.');
        return dot < 0 ? call : call.substring(0, dot);
    }

    private static String id(final Map<String, String> ids, final String key) {
        return ids.computeIfAbsent(key, ignored -> "n" + ids.size());
    }

    /** A part of a file name: lower case, only letters, digits and hyphens. */
    static String fileName(final String text) {
        final String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return cleaned.isEmpty() ? "root" : cleaned;
    }
}
