package de.kimmlingen.dddlens.adapter.out.java.api;

import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientStyle;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Building block for technologies whose client libraries a class calls itself to reach a partner over HTTP. It
 * reads the calls of the class in order: template methods that carry the HTTP method ({@code getForObject}), fluent
 * calls that set the method and then the address ({@code get().uri(...)}) or the address and then send
 * ({@code target(...).path(...).request().get()}), and the base address given to a builder. The address of the
 * partner is a constant, else a configuration value of a field that names an address.
 */
public final class ClientCalls {

    private static final Pattern ADDRESS_KEY = Pattern.compile("(?i)url|uri|host|address|endpoint");

    private final List<String> owners;
    private final List<String> templates;
    private final Map<String, String> templateMethods;
    private final Map<String, String> fluentMethods;
    private final List<String> invocations;
    private final Map<String, Set<String>> baseAddresses;
    private final List<String> httpMethodTypes;

    private ClientCalls(final Builder builder) {
        owners = List.copyOf(builder.owners);
        templates = List.copyOf(builder.templates);
        templateMethods = Map.copyOf(builder.templateMethods);
        fluentMethods = Map.copyOf(builder.fluentMethods);
        invocations = List.copyOf(builder.invocations);
        baseAddresses = Map.copyOf(builder.baseAddresses);
        httpMethodTypes = List.copyOf(builder.httpMethodTypes);
    }

    /**
     * Starts the description of the client libraries of a technology.
     *
     * @param owners prefixes of the internal names of the client types
     * @return the builder
     */
    public static Builder of(final String... owners) {
        return new Builder(List.of(owners));
    }

    /**
     * Tells whether a class calls one of the client types.
     *
     * @param type the class
     * @param code the code of the application
     * @return {@code true} if it does
     */
    public boolean calls(final JavaType type, final JavaCode code) {
        return !type.isInterface() && code.calls(type).stream().anyMatch(site -> site.ownerStartsWith(owners));
    }

    /**
     * Reads the client a class is by its calls.
     *
     * @param type the class
     * @param code the code of the application
     * @return the client; empty if the class calls none of the client types
     */
    public Optional<ClientUse> read(final JavaType type, final JavaCode code) {
        if (type.isInterface()) {
            return Optional.empty();
        }
        final List<CallSite> sites = code.calls(type);
        if (sites.stream().noneMatch(site -> site.ownerStartsWith(owners))) {
            return Optional.empty();
        }
        final String base = base(sites);
        final List<Operation> operations = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        final List<String> addresses = new ArrayList<>();
        String pendingVerb = null;
        String pendingAddress = null;
        for (final CallSite site : sites) {
            if (!site.ownerStartsWith(owners)) {
                continue;
            }
            final String address = site.arguments().isEmpty() ? null : site.arguments().getFirst().nonBlankText();
            if (templates.stream().anyMatch(site.owner()::contains)) {
                final String verb = templateMethods.get(site.name());
                if (verb != null) {
                    final String method = HttpEndpoint.ANY.equals(verb) ? exchangeMethod(site) : verb;
                    add(operations, seen, addresses, site.method(), method, address, base);
                }
                continue;
            }
            final String fluent = fluentMethods.get(site.name());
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
                if (site.ownerStartsWith(invocations)) {
                    add(operations, seen, addresses, site.method(), fluent, pendingAddress, base);
                    pendingAddress = null;
                } else {
                    pendingVerb = fluent;
                }
            }
        }
        final String target = target(base, addresses).orElseGet(() -> configuredKey(type, code).orElse(null));
        return Optional.of(new ClientUse(TypeRef.of(type.name()), operations, List.of(), target, type.simpleName(),
            ClientStyle.PROGRAMMATIC));
    }

    private String exchangeMethod(final CallSite site) {
        return site.arguments().stream().map(this::httpMethod).flatMap(Optional::stream).findFirst()
            .orElse(HttpEndpoint.ANY);
    }

    private Optional<String> httpMethod(final CallSite.Argument value) {
        if (value.field() == null) {
            return Optional.empty();
        }
        for (final String type : httpMethodTypes) {
            if (value.field().startsWith(type + ".")) {
                return Optional.of(value.field().substring(type.length() + 1));
            }
        }
        return Optional.empty();
    }

    private String base(final List<CallSite> sites) {
        for (final CallSite site : sites) {
            for (final Map.Entry<String, Set<String>> builder : baseAddresses.entrySet()) {
                if (site.owner().startsWith(builder.getKey()) && builder.getValue().contains(site.name())
                    && !site.arguments().isEmpty()) {
                    final String text = site.arguments().getFirst().nonBlankText();
                    if (text != null) {
                        return text;
                    }
                }
            }
        }
        return null;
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
     * Returns the path of an address: without scheme, host and port, leading placeholder and query.
     *
     * @param address the address or {@code null}
     * @return the path; {@code null} if the address is unknown
     */
    public static String path(final String address) {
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

    private static Optional<String> target(final String base, final List<String> addresses) {
        if (base != null) {
            return Optional.of(base);
        }
        return addresses.stream().filter(ClientCalls::absolute).findFirst();
    }

    /**
     * The configuration key of the address of a client: a field, also one set from a constructor parameter, injected
     * with a key naming an address; as placeholder without default, e.g. {@code ${partner.url}}.
     */
    private static Optional<String> configuredKey(final JavaType type, final JavaCode code) {
        for (final JavaField field : type.instanceFields()) {
            final Optional<String> key = code.configuredValue(field);
            if (key.isPresent() && ADDRESS_KEY.matcher(key.get()).find()) {
                return Optional.of(ConfigurationValue.placeholder(key.get()).map(ConfigurationValue::asPlaceholder)
                    .orElse(key.get()));
            }
        }
        return Optional.empty();
    }

    /**
     * Describes the client libraries of a technology.
     */
    public static final class Builder {

        private final List<String> owners;
        private final List<String> templates = new ArrayList<>();
        private final Map<String, String> templateMethods = new LinkedHashMap<>();
        private final Map<String, String> fluentMethods = new LinkedHashMap<>();
        private final List<String> invocations = new ArrayList<>();
        private final Map<String, Set<String>> baseAddresses = new LinkedHashMap<>();
        private final List<String> httpMethodTypes = new ArrayList<>();

        private Builder(final List<String> owners) {
            this.owners = owners;
        }

        /**
         * Names template clients, whose methods carry the HTTP method themselves.
         *
         * @param parts   parts of the internal names of the template types, e.g. {@code Template}
         * @param methods method name to HTTP method; {@link HttpEndpoint#ANY} if it is an argument
         * @return this builder
         */
        public Builder templates(final List<String> parts, final Map<String, String> methods) {
            templates.addAll(parts);
            templateMethods.putAll(methods);
            return this;
        }

        /**
         * Names the fluent methods that start a request with their HTTP method.
         *
         * @param methods method name to HTTP method
         * @return this builder
         */
        public Builder fluent(final Map<String, String> methods) {
            fluentMethods.putAll(methods);
            return this;
        }

        /**
         * Names client types whose fluent methods send at once, with the address given before.
         *
         * @param prefixes prefixes of internal names
         * @return this builder
         */
        public Builder invocations(final String... prefixes) {
            invocations.addAll(List.of(prefixes));
            return this;
        }

        /**
         * Names the methods of a builder that set the base address.
         *
         * @param type    internal name of the builder type
         * @param methods method names
         * @return this builder
         */
        public Builder baseAddress(final String type, final String... methods) {
            baseAddresses.computeIfAbsent(type, key -> new LinkedHashSet<>()).addAll(List.of(methods));
            return this;
        }

        /**
         * Names the types whose constants name an HTTP method.
         *
         * @param types internal names
         * @return this builder
         */
        public Builder httpMethodTypes(final String... types) {
            httpMethodTypes.addAll(List.of(types));
            return this;
        }

        /**
         * Freezes the description.
         *
         * @return the building block
         */
        public ClientCalls build() {
            return new ClientCalls(this);
        }
    }
}
