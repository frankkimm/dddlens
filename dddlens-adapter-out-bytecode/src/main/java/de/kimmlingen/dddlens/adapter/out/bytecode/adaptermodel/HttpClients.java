package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.CallSites.Site;
import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.CallSites.Value;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientStyle;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Recognises clients of partner systems over HTTP: declared Feign clients with name, address and operations, and
 * classes that call an HTTP client library themselves (Spring {@code RestTemplate}, {@code WebClient},
 * {@code RestClient}, the Jakarta REST client). The address comes from a constant: a string in the calling method or
 * a {@code static final} field, a base address given to a client builder, or a configuration key the class injects
 * with {@code @Value} or {@code @ConfigProperty}. Without one the target stays unknown.
 */
final class HttpClients {

    private static final Pattern ADDRESS_KEY = Pattern.compile("(?i)url|uri|host|address|endpoint");

    private final CodeTypes code;
    private final WebEndpoints endpoints;
    private final CallSiteCache calls;

    /**
     * Creates the reader.
     *
     * @param code      own types and class path
     * @param endpoints reader of Spring and Jakarta REST mappings
     * @param calls     calls and constants of the classes
     */
    HttpClients(final CodeTypes code, final WebEndpoints endpoints, final CallSiteCache calls) {
        this.code = code;
        this.endpoints = endpoints;
        this.calls = calls;
    }

    /**
     * Checks whether a type is a declared Feign client.
     *
     * @param type the type
     * @return {@code true} for an interface with {@code @FeignClient}
     */
    static boolean feign(final TypeDescription type) {
        return type.isInterface() && feignAnnotation(type).isPresent();
    }

    private static Optional<AnnotationDescription> feignAnnotation(final TypeDescription type) {
        return FrameworkCatalog.FEIGN_CLIENTS.stream().map(name -> AdapterTypes.annotation(type, name))
            .flatMap(Optional::stream).findFirst();
    }

    /**
     * Name, address and path of a Feign client.
     *
     * @param type the client
     * @return the declaration; empty if the type is no Feign client
     */
    static Optional<Declaration> declaration(final TypeDescription type) {
        return feignAnnotation(type).map(annotation -> new Declaration(
            first(annotation, "name").or(() -> first(annotation, "value")).orElse(null),
            first(annotation, "url").orElse(null), first(annotation, "path").orElse(null)));
    }

    private static Optional<String> first(final AnnotationDescription annotation, final String property) {
        return WebEndpoints.texts(annotation, property).stream().findFirst();
    }

    /**
     * Operations of a Feign client from its Spring or Jakarta REST mappings.
     *
     * @param client      the client
     * @param declaration its declaration
     * @return the operations
     */
    List<Operation> feignOperations(final TypeDescription client, final Declaration declaration) {
        return endpoints.clientOperations(client, declaration.path());
    }

    /**
     * Reads the HTTP calls of a class that calls a client library itself.
     *
     * @param type the class
     * @return the client; empty if the class makes no HTTP call
     */
    Optional<ClientUse> programmatic(final TypeDescription type) {
        if (type.isInterface()) {
            return Optional.empty();
        }
        final List<Site> sites = calls.sites(type.getName());
        if (sites.stream().noneMatch(site -> FrameworkCatalog.startsWithAny(site.owner(),
            FrameworkCatalog.HTTP_CLIENTS))) {
            return Optional.empty();
        }
        final String base = base(sites);
        final List<Operation> operations = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        final List<String> addresses = new ArrayList<>();
        String pendingVerb = null;
        String pendingAddress = null;
        for (final Site site : sites) {
            if (!FrameworkCatalog.startsWithAny(site.owner(), FrameworkCatalog.HTTP_CLIENTS)) {
                continue;
            }
            final String address = site.arguments().isEmpty() ? null : text(site.arguments().getFirst());
            if (site.owner().contains("RestTemplate") || site.owner().contains("RestOperations")) {
                final String verb = FrameworkCatalog.REST_TEMPLATE_METHODS.get(site.name());
                if (verb != null) {
                    final String method = HttpEndpoint.ANY.equals(verb) ? exchangeMethod(site) : verb;
                    add(operations, seen, addresses, site.method(), method, address, base);
                }
                continue;
            }
            final String fluent = FrameworkCatalog.FLUENT_METHODS.get(site.name());
            if ("uri".equals(site.name()) || "target".equals(site.name())) {
                pendingAddress = address;
                if (pendingVerb != null && "uri".equals(site.name())) {
                    add(operations, seen, addresses, site.method(), pendingVerb, pendingAddress, base);
                    pendingVerb = null;
                    pendingAddress = null;
                }
            } else if ("path".equals(site.name()) && pendingAddress != null && address != null) {
                pendingAddress = join(pendingAddress, address);
            } else if ("method".equals(site.name()) && !site.arguments().isEmpty()) {
                pendingVerb = httpMethod(site.arguments().getFirst()).orElse(HttpEndpoint.ANY);
            } else if (fluent != null) {
                if (site.owner().startsWith("jakarta/ws/rs/client/") || site.owner().startsWith("javax/ws/rs/client/")) {
                    add(operations, seen, addresses, site.method(), fluent, pendingAddress, base);
                    pendingAddress = null;
                } else {
                    pendingVerb = fluent;
                }
            }
        }
        final String target = target(base, addresses).orElseGet(() -> configuredKey(type).orElse(null));
        return Optional.of(new ClientUse(TypeRef.of(type.getName()), operations, List.of(), target,
            type.getSimpleName(), ClientStyle.PROGRAMMATIC));
    }

    /**
     * HTTP method of an {@code exchange} call: the constant of {@code HttpMethod} among its arguments.
     */
    private static String exchangeMethod(final Site site) {
        return site.arguments().stream().map(HttpClients::httpMethod).flatMap(Optional::stream).findFirst()
            .orElse(HttpEndpoint.ANY);
    }

    private static Optional<String> httpMethod(final Value value) {
        if (value.field() != null && value.field().startsWith(FrameworkCatalog.HTTP_METHOD + ".")) {
            return Optional.of(value.field().substring(FrameworkCatalog.HTTP_METHOD.length() + 1));
        }
        return Optional.empty();
    }

    /**
     * Base address given to a builder of a client, e.g. {@code WebClient.builder().baseUrl("http://routing")}.
     */
    private static String base(final List<Site> sites) {
        for (final Site site : sites) {
            for (final Map.Entry<String, Set<String>> builder : FrameworkCatalog.BASE_ADDRESSES.entrySet()) {
                if (site.owner().startsWith(builder.getKey()) && builder.getValue().contains(site.name())
                    && !site.arguments().isEmpty()) {
                    final String text = text(site.arguments().getFirst());
                    if (text != null) {
                        return text;
                    }
                }
            }
        }
        return null;
    }

    private static String text(final Value value) {
        return value.constant() && !value.text().isBlank() ? value.text().strip() : null;
    }

    private static void add(final List<Operation> operations, final Set<String> seen, final List<String> addresses,
            final String method, final String verb, final String address, final String base) {
        if (address != null) {
            addresses.add(address);
        }
        final String path = path(address == null ? null : absolute(address) ? address : join(base, address));
        if (path == null) {
            return;
        }
        final HttpEndpoint endpoint = new HttpEndpoint(verb, "", path);
        if (seen.add(method + " " + endpoint.method() + " " + endpoint.path())) {
            operations.add(new Operation(method, "", List.of(), endpoint));
        }
    }

    private static boolean absolute(final String address) {
        return address.contains("://") || address.startsWith("${");
    }

    private static String join(final String base, final String address) {
        if (base == null) {
            return address;
        }
        final String head = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        return head + (address.startsWith("/") ? address : "/" + address);
    }

    /**
     * Path of an address: without scheme, host and port, leading placeholder and query.
     *
     * @param address the address or {@code null}
     * @return the path; {@code null} if the address is unknown
     */
    static String path(final String address) {
        if (address == null) {
            return null;
        }
        String rest = address;
        final int scheme = rest.indexOf("://");
        if (scheme >= 0) {
            final int slash = rest.indexOf('/', scheme + 3);
            rest = slash < 0 ? "" : rest.substring(slash);
        } else if (rest.startsWith("${")) {
            final int end = rest.indexOf('}');
            rest = end < 0 ? "" : rest.substring(end + 1);
        }
        final int query = rest.indexOf('?');
        if (query >= 0) {
            rest = rest.substring(0, query);
        }
        return rest.isEmpty() ? "/" : rest.startsWith("/") ? rest : "/" + rest;
    }

    /**
     * Target of the calls: the base address or the first absolute address.
     */
    private static Optional<String> target(final String base, final List<String> addresses) {
        if (base != null) {
            return Optional.of(base);
        }
        return addresses.stream().filter(HttpClients::absolute).findFirst();
    }

    /**
     * Configuration key of an address the class injects into a field, e.g. {@code @Value("${routing.url}")}; only
     * keys that name an address (url, uri, host, address, endpoint) count.
     */
    private Optional<String> configuredKey(final TypeDescription type) {
        for (final FieldDescription field : code.instanceFields(type)) {
            final Optional<String> key = AdapterTypes.annotation(field, FrameworkCatalog.VALUE)
                .flatMap(value -> AdapterTypes.text(value, "value"))
                .or(() -> AdapterTypes.annotation(field, FrameworkCatalog.CONFIG_PROPERTY)
                    .flatMap(value -> AdapterTypes.text(value, "name")).map(name -> "${" + name + "}"));
            if (key.isPresent() && ADDRESS_KEY.matcher(key.get()).find()) {
                return key;
            }
        }
        return Optional.empty();
    }

    /**
     * Declaration of a Feign client.
     *
     * @param name name of the partner system, or {@code null}
     * @param url  address, or {@code null}
     * @param path path of all operations, or {@code null}
     */
    record Declaration(String name, String url, String path) {
    }
}
