package de.kimmlingen.dddlens.adapter.out.java.spring.web;

import de.kimmlingen.dddlens.adapter.out.java.api.ClientCalls;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaAnnotation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaField;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaMethod;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaParameter;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.adapter.out.java.api.PathMappings;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Spring Web: controllers of Spring MVC with their mappings ({@code @RestController}, {@code @Controller},
 * {@code @RequestMapping} and the mappings of one HTTP method), the mappings on declared client interfaces, and the
 * HTTP clients of Spring ({@code RestTemplate}, {@code RestClient}, {@code WebClient}) with base addresses and
 * configuration values ({@code @Value}).
 */
public class SpringWebTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-spring-web";

    private static final String WEB = "org.springframework.web.bind.annotation.";
    private static final String REST_CONTROLLER = WEB + "RestController";
    private static final String CONTROLLER = "org.springframework.stereotype.Controller";
    private static final String RESPONSE_BODY = WEB + "ResponseBody";
    private static final String REQUEST_MAPPING = WEB + "RequestMapping";
    private static final Map<String, String> METHOD_MAPPINGS = Map.of(WEB + "GetMapping", "GET",
        WEB + "PostMapping", "POST", WEB + "PutMapping", "PUT", WEB + "DeleteMapping", "DELETE",
        WEB + "PatchMapping", "PATCH");
    private static final Set<String> VIEW_RESULTS = Set.of("java.lang.String", "void",
        "org.springframework.web.servlet.ModelAndView", "org.springframework.web.servlet.View");
    private static final String VALUE = "org.springframework.beans.factory.annotation.Value";

    private static final ClientCalls CLIENTS = ClientCalls.of("org/springframework/web/client/RestTemplate",
            "org/springframework/web/client/RestOperations", "org/springframework/web/client/RestClient",
            "org/springframework/web/reactive/function/client/WebClient")
        .templates(List.of("RestTemplate", "RestOperations"), Map.ofEntries(Map.entry("getForObject", "GET"),
            Map.entry("getForEntity", "GET"), Map.entry("postForObject", "POST"), Map.entry("postForEntity", "POST"),
            Map.entry("postForLocation", "POST"), Map.entry("put", "PUT"), Map.entry("delete", "DELETE"),
            Map.entry("patchForObject", "PATCH"), Map.entry("headForHeaders", "HEAD"),
            Map.entry("optionsForAllow", "OPTIONS"), Map.entry("exchange", HttpEndpoint.ANY),
            Map.entry("execute", HttpEndpoint.ANY)))
        .fluent(Map.of("get", "GET", "post", "POST", "put", "PUT", "delete", "DELETE", "patch", "PATCH",
            "head", "HEAD", "options", "OPTIONS"))
        .baseAddress("org/springframework/web/reactive/function/client/WebClient", "baseUrl", "create")
        .baseAddress("org/springframework/web/client/RestClient", "baseUrl", "create")
        .baseAddress("org/springframework/boot/web/client/RestTemplateBuilder", "rootUri")
        .httpMethodTypes("org/springframework/http/HttpMethod")
        .build();

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public SpringWebTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public boolean controller(final JavaType type, final JavaCode code) {
        return !type.isInterface() && !type.isAbstract() && !type.isAnnotation()
            && type.annotated(REST_CONTROLLER, CONTROLLER);
    }

    @Override
    public List<Operation> endpoints(final JavaType type, final JavaCode code) {
        final boolean restController = type.annotated(REST_CONTROLLER, RESPONSE_BODY);
        if (!restController && !type.annotated(CONTROLLER)) {
            return List.of();
        }
        final List<JavaType> supertypes = PathMappings.supertypes(type, code);
        final List<String> classPaths = typePaths(type, supertypes);
        final List<Operation> result = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        // the mappings of an interface generated by the build are missing in the sources: its description completes
        final boolean generated = restController && PathMappings.implementsGenerated(type, code);
        for (final JavaMethod method : PathMappings.handlerMethods(type, supertypes)) {
            final List<JavaMethod> declarations = PathMappings.declarations(method, supertypes);
            final Optional<Mapping> found = mapping(declarations);
            found.ifPresent(mapping -> {
                final boolean page = !restController && page(method, declarations);
                for (final String classPath : classPaths) {
                    for (final String methodPath : mapping.paths()) {
                        for (final String verb : mapping.methods()) {
                            PathMappings.add(result, seen, method, new HttpEndpoint(verb, classPath, methodPath, page));
                        }
                    }
                }
            });
            if (found.isEmpty() && generated && PathMappings.declaredBy(type, method)) {
                classPaths.forEach(classPath -> PathMappings.addGenerated(result, seen, method, classPath));
            }
        }
        return result;
    }

    @Override
    public List<Operation> clientOperations(final JavaType client, final String typePath, final JavaCode code) {
        final List<JavaType> supertypes = PathMappings.supertypes(client, code);
        final List<String> classPaths = typePath != null ? List.of(typePath) : typePaths(client, supertypes);
        final List<Operation> result = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        final List<JavaType> all = new ArrayList<>();
        all.add(client);
        all.addAll(supertypes);
        for (final JavaType api : all) {
            for (final JavaMethod method : api.methods()) {
                if (method.isStatic()) {
                    continue;
                }
                mapping(List.of(method)).ifPresent(mapping -> {
                    for (final String classPath : classPaths) {
                        for (final String methodPath : mapping.paths()) {
                            for (final String verb : mapping.methods()) {
                                PathMappings.add(result, seen, method,
                                    new HttpEndpoint(verb, classPath, methodPath, false));
                            }
                        }
                    }
                });
            }
        }
        return result;
    }

    @Override
    public Optional<ClientUse> programmaticClient(final JavaType type, final JavaCode code) {
        return CLIENTS.read(type, code);
    }

    @Override
    public Optional<String> configuredValue(final JavaField field) {
        return field.annotation(VALUE).flatMap(value -> value.text("value"));
    }

    @Override
    public Optional<String> configuredValue(final JavaParameter parameter) {
        return parameter.annotation(VALUE).flatMap(value -> value.text("value"));
    }

    @Override
    public Set<String> recognisedTypes() {
        final Set<String> names = new LinkedHashSet<>(List.of(REST_CONTROLLER, CONTROLLER, REQUEST_MAPPING,
            RESPONSE_BODY, "org.springframework.web.client.RestTemplate",
            "org.springframework.web.client.RestOperations", "org.springframework.web.client.RestClient",
            "org.springframework.web.reactive.function.client.WebClient"));
        names.addAll(METHOD_MAPPINGS.keySet());
        return names;
    }

    /**
     * Whether a method of a {@code @Controller} without {@code @ResponseBody} delivers a page: it returns a view
     * name, a view or nothing.
     */
    private static boolean page(final JavaMethod method, final List<JavaMethod> declarations) {
        if (declarations.stream().anyMatch(declaration -> declaration.annotated(RESPONSE_BODY))) {
            return false;
        }
        return VIEW_RESULTS.contains(method.returnType().name());
    }

    /**
     * Paths of the class: those of its {@code @RequestMapping} or of the first supertype with one; one empty path
     * without.
     */
    private static List<String> typePaths(final JavaType type, final List<JavaType> supertypes) {
        final List<JavaType> candidates = new ArrayList<>();
        candidates.add(type);
        candidates.addAll(supertypes);
        for (final JavaType candidate : candidates) {
            final Optional<JavaAnnotation> mapping = candidate.annotation(REQUEST_MAPPING);
            if (mapping.isPresent()) {
                final List<String> paths = paths(mapping.get());
                return paths.isEmpty() ? List.of("") : paths;
            }
        }
        return List.of("");
    }

    /**
     * Mapping of a method: from the first declaration with a mapping annotation.
     */
    private static Optional<Mapping> mapping(final List<JavaMethod> declarations) {
        for (final JavaMethod declaration : declarations) {
            for (final JavaAnnotation annotation : declaration.annotations()) {
                final String verb = METHOD_MAPPINGS.get(annotation.name());
                if (verb != null) {
                    return Optional.of(new Mapping(orEmpty(paths(annotation)), List.of(verb)));
                }
                if (REQUEST_MAPPING.equals(annotation.name())) {
                    final List<String> verbs = annotation.enumerations("method");
                    return Optional.of(new Mapping(orEmpty(paths(annotation)),
                        verbs.isEmpty() ? List.of(HttpEndpoint.ANY) : verbs));
                }
            }
        }
        return Optional.empty();
    }

    private static List<String> orEmpty(final List<String> paths) {
        return paths.isEmpty() ? List.of("") : paths;
    }

    private static List<String> paths(final JavaAnnotation mapping) {
        final List<String> paths = new ArrayList<>(mapping.texts("value"));
        mapping.texts("path").stream().filter(path -> !paths.contains(path)).forEach(paths::add);
        return paths;
    }

    /**
     * Paths and HTTP methods of a mapping.
     */
    private record Mapping(List<String> paths, List<String> methods) {
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("org.springframework:spring-web", LibraryGroup.WEB)
            .library("org.springframework:spring-webmvc", LibraryGroup.WEB)
            .library("org.springframework:spring-webflux", LibraryGroup.WEB)
            .library("org.springframework.boot:spring-boot-starter-web", LibraryGroup.WEB)
            .library("org.springframework.boot:spring-boot-starter-webflux", LibraryGroup.WEB)
            .http(REST_CONTROLLER, CONTROLLER).inbound(REQUEST_MAPPING)
            .httpPackages("org.springframework.http.", "org.springframework.web.");
    }
}
