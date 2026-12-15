package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.api.CallSite;
import de.kimmlingen.dddlens.adapter.out.java.api.DeclaredClient;
import de.kimmlingen.dddlens.adapter.out.java.api.EntityMapping;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaMethod;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationRead;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.FactConflict;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Serialization;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.spi.ExtensionException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.method.ParameterDescription;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.pool.TypePool;

/**
 * The technologies of a run as the readers of this package ask them: every question goes to all technologies, in the
 * order of their identifiers, and their answers are merged. The readers name no technology themselves.
 */
final class JavaTechnologies {

    private static volatile List<JavaTechnology> shipped;

    private final List<JavaTechnology> technologies;
    private final BytecodeCode code;
    private final CallSiteCache calls;
    private final List<FactConflict> conflicts = new ArrayList<>();

    /**
     * Creates the technologies of a run over the code of an application.
     *
     * @param technologies the enabled technologies, in the order of their identifiers
     * @param types        own types and class path
     * @param calls        calls and constants of the classes
     * @param basePackage  base package of the own types
     * @param entries      analysed entries
     */
    JavaTechnologies(final List<JavaTechnology> technologies, final CodeTypes types, final CallSiteCache calls,
            final String basePackage, final List<Path> entries) {
        this.technologies = List.copyOf(technologies);
        this.calls = calls;
        final Set<String> factories = new LinkedHashSet<>();
        technologies.forEach(technology -> factories.addAll(ask(technology, JavaTechnology::valueFactories)));
        calls.factories(factories);
        final Set<String> serializers = new LinkedHashSet<>();
        technologies.forEach(technology -> serializers.addAll(ask(technology, JavaTechnology::serializers)));
        this.code = new BytecodeCode(types, calls, basePackage, entries, this::configuredValue, serializers);
    }

    /**
     * Tells whether a class calls a method of a type anywhere in its code.
     *
     * @param className binary name of the calling class
     * @param owner     binary name of the called type
     * @param method    name of the called method
     * @return {@code true} if a call site names it
     */
    boolean calls(final String className, final String owner, final String method) {
        final String internal = owner.replace('.', '/');
        return calls.sites(className).stream().anyMatch(site -> site.owner().equals(internal)
            && site.name().equals(method));
    }

    /**
     * Returns all technologies found on the class path of dddlens, in the order of their identifiers.
     *
     * @return the technologies
     */
    static List<JavaTechnology> shipped() {
        List<JavaTechnology> result = shipped;
        if (result == null) {
            result = ServiceLoader.load(JavaTechnology.class, JavaTechnologies.class.getClassLoader()).stream()
                .map(ServiceLoader.Provider::get).sorted(Comparator.comparing(technology -> technology.describe().id()))
                .toList();
            shipped = result;
        }
        return result;
    }

    /**
     * Returns the code of the application as the technologies see it.
     *
     * @return the code
     */
    JavaCode code() {
        return code;
    }

    private JavaType type(final TypeDescription type) {
        return BytecodeModel.type(type, code.codeTypes());
    }

    // ---------------------------------------------------------------------------------------- configuration

    /** Annotation of SmallRye Config on an interface that maps the keys below a prefix to its methods. */
    private static final String CONFIG_MAPPING = "io.smallrye.config.ConfigMapping";

    private static final String WITH_NAME = "io.smallrye.config.WithName";

    private static final String WITH_DEFAULT = "io.smallrye.config.WithDefault";

    /** Blocks of messaging channels, which the channels themselves describe. */
    private static final String MESSAGING = "mp.messaging.";

    private static final java.util.regex.Pattern PLACEHOLDER = java.util.regex.Pattern.compile(
        "^\\$\\{([^}:]+)(?::(.*))?}$");

    /**
     * The keys of the configuration a class reads: fields and parameters of constructors and methods that a
     * technology names as configured, e.g. through {@code @ConfigProperty} or {@code @Value}, and the methods of a
     * {@code @ConfigMapping} interface below its prefix. Keys of messaging channels are left to the channels.
     *
     * @param type the class
     * @return the keys with the default the code names and the member reading it
     */
    List<ConfigurationRead> configurationReads(final TypeDescription type) {
        final TypeRef ref = TypeRef.of(type.getName());
        final List<ConfigurationRead> reads = new ArrayList<>();
        final JavaType wrapped = type(type);
        final List<de.kimmlingen.dddlens.adapter.out.java.api.JavaField> fields = new ArrayList<>(
            wrapped.instanceFields());
        fields.addAll(wrapped.staticFields());
        for (final de.kimmlingen.dddlens.adapter.out.java.api.JavaField field : fields) {
            if (field.annotations().isEmpty()) {
                continue;
            }
            configured(technology -> technology.configuredValue(field)).flatMap(text -> read(text, ref, field.name()))
                .ifPresent(reads::add);
        }
        for (final MethodDescription method : type.getDeclaredMethods()) {
            final String owner = method.isConstructor() ? "<init>" : method.getName();
            for (final ParameterDescription parameter : method.getParameters()) {
                // only annotated parameters name a key; the others are not asked, so that their types, which may
                // be missing from the class path, are never resolved
                if (parameter.getDeclaredAnnotations().isEmpty()) {
                    continue;
                }
                final de.kimmlingen.dddlens.adapter.out.java.api.JavaParameter wrappedParameter = BytecodeModel
                    .parameter(parameter);
                configured(technology -> technology.configuredValue(wrappedParameter))
                    .flatMap(text -> read(text, ref, owner + "(" + wrappedParameter.name() + ")"))
                    .ifPresent(reads::add);
            }
        }
        if (type.isInterface()) {
            wrapped.annotation(CONFIG_MAPPING).flatMap(mapping -> mapping.text("prefix")).ifPresent(prefix ->
                wrapped.methods().stream().filter(method -> method.parameters().isEmpty() && !method.isStatic())
                    .forEach(method -> reads.add(mapped(prefix, method, ref))));
        }
        return reads.stream().filter(read -> !read.key().startsWith(MESSAGING)).toList();
    }

    /**
     * The value a technology names for a member; nothing when the type of the member is missing from the class path,
     * e.g. the body of an endpoint from a library the analysis does not have: such a member reads no configuration.
     */
    private Optional<String> configured(final Function<JavaTechnology, Optional<String>> question) {
        try {
            return first(question);
        } catch (final ExtensionException e) {
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof TypePool.Resolution.NoSuchTypeException) {
                    return Optional.empty();
                }
            }
            throw e;
        }
    }

    /**
     * Reads a placeholder as the code writes it, {@code ${key}} or {@code ${key:default}}; an empty default is a
     * default, as Spring and MicroProfile read it.
     */
    private static Optional<ConfigurationRead> read(final String text, final TypeRef type, final String member) {
        final java.util.regex.Matcher matcher = PLACEHOLDER.matcher(text.strip());
        if (!matcher.matches() || matcher.group(1).isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new ConfigurationRead(matcher.group(1), matcher.group(2),
            List.of(new ConfigurationRead.Reader(type, member))));
    }

    /**
     * The key of a method of a mapping interface: the prefix and the name the method gives itself with
     * {@code @WithName}, else its name in kebab case; a default from {@code @WithDefault}, and an empty one for an
     * optional value.
     */
    private static ConfigurationRead mapped(final String prefix, final JavaMethod method, final TypeRef type) {
        final String name = method.annotation(WITH_NAME).flatMap(annotation -> annotation.text("value"))
            .orElseGet(() -> kebab(method.name()));
        final String returned = method.returnType().name();
        final String fallback = method.annotation(WITH_DEFAULT).flatMap(annotation -> annotation.text("value"))
            .orElse(returned.startsWith("java.util.Optional") ? "" : null);
        return new ConfigurationRead(prefix.isBlank() ? name : prefix + "." + name, fallback,
            List.of(new ConfigurationRead.Reader(type, method.name() + "()")));
    }

    /** A name in camel case in kebab case, {@code maxSize} → {@code max-size}. */
    private static String kebab(final String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1-$2").toLowerCase(java.util.Locale.ROOT);
    }

    // ---------------------------------------------------------------------------------------- inbound HTTP

    boolean controller(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return any(technology -> technology.controller(wrapped, code));
    }

    List<Operation> endpoints(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return merged(type.getName(), technology -> technology.endpoints(wrapped, code));
    }

    Optional<String> path(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return first(technology -> technology.path(wrapped));
    }

    /**
     * Path of a type: its own or that of the nearest supertype that declares one.
     *
     * @param type the type
     * @return the path; empty if none declares one
     */
    String typePath(final TypeDescription type) {
        final Optional<String> own = path(type);
        if (own.isPresent()) {
            return own.get();
        }
        for (final String name : code.codeTypes().allSupertypes(type)) {
            final Optional<String> inherited = code.codeTypes().describe(name).flatMap(this::path);
            if (inherited.isPresent()) {
                return inherited.get();
            }
        }
        return "";
    }

    Optional<HttpEndpoint> endpoint(final MethodDescription method, final String typePath) {
        final JavaMethod wrapped = BytecodeModel.method(method);
        return first(technology -> technology.endpoint(wrapped, typePath));
    }

    List<Operation> clientOperations(final TypeDescription client, final String typePath) {
        final JavaType wrapped = type(client);
        return merged(client.getName(), technology -> technology.clientOperations(wrapped, typePath, code));
    }

    // ---------------------------------------------------------------------------------------- HTTP clients

    Optional<DeclaredClient> declaration(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return first(technology -> technology.declaredClient(wrapped));
    }

    boolean declared(final TypeDescription type) {
        return declaration(type).isPresent();
    }

    boolean restClient(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return any(technology -> technology.restClient(wrapped));
    }

    /**
     * The key of the configuration a REST client names its partner by, e.g. {@code configKey} of MicroProfile.
     *
     * @param type the client
     * @return the key; empty if no technology finds one
     */
    Optional<String> restClientKey(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return first(technology -> technology.restClientKey(wrapped));
    }

    Optional<ClientUse> programmatic(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return first(technology -> technology.programmaticClient(wrapped, code));
    }

    /**
     * Configuration value of a field: from its own annotations or, if a constructor sets it from a parameter, from
     * the annotations of that parameter.
     */
    private Optional<String> configuredValue(final de.kimmlingen.dddlens.adapter.out.java.api.JavaField field) {
        for (final JavaTechnology technology : technologies) {
            final Optional<String> value = ask(technology, it -> it.configuredValue(field));
            if (value.isPresent()) {
                return value;
            }
        }
        return BytecodeModel.description(field).flatMap(this::constructorParameter).flatMap(parameter -> {
            for (final JavaTechnology technology : technologies) {
                final Optional<String> value = ask(technology, it -> it.configuredValue(parameter));
                if (value.isPresent()) {
                    return value;
                }
            }
            return Optional.<String>empty();
        });
    }

    private Optional<de.kimmlingen.dddlens.adapter.out.java.api.JavaParameter> constructorParameter(
            final FieldDescription field) {
        final TypeDescription owner = field.getDeclaringType().asErasure();
        return calls.assignment(owner.getName(), field.getName()).flatMap(assignment -> owner
            .getDeclaredMethods().stream()
            .filter(method -> method.isConstructor() && method.getDescriptor().equals(assignment.constructor()))
            .findFirst()
            .filter(constructor -> assignment.parameter() < constructor.getParameters().size())
            .map(constructor -> BytecodeModel.parameter(constructor.getParameters().get(assignment.parameter()))));
    }

    // ------------------------------------------------------------------------------------------- messaging

    List<MessageChannel> received(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return inMethodOrder(wrapped, channels(technology -> technology.received(wrapped, code)));
    }

    /**
     * What the code does with business processes, by all technologies together.
     *
     * @return the process code
     */
    ProcessCode processes() {
        ProcessCode result = ProcessCode.NONE;
        for (final JavaTechnology technology : technologies) {
            result = result.and(technology.processes(code));
        }
        return result;
    }

    List<MessageChannel> sent(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return inMethodOrder(wrapped, channels(technology -> technology.sent(wrapped, code)));
    }

    /**
     * The own types the methods of a class serialise with a serialiser a technology names, e.g. before they store the
     * text in a table another use case sends from.
     *
     * @param type the class
     * @return per method the serialised own types; empty for interfaces
     */
    List<Serialization> serializations(final TypeDescription type) {
        final JavaType wrapped = type(type);
        if (wrapped.isInterface()) {
            return List.of();
        }
        final Map<String, Set<TypeRef>> byMethod = new LinkedHashMap<>();
        final List<CallSite> calls = code.calls(wrapped);
        final String self = type.getName().replace('.', '/');
        for (final CallSite site : calls) {
            if (!code.serializes(site) || site.arguments().isEmpty()) {
                continue;
            }
            final String serialised = site.arguments().getFirst().type();
            if (serialised != null && code.find(serialised).isPresent()) {
                byMethod.computeIfAbsent(site.method(), ignored -> new LinkedHashSet<>()).add(TypeRef.of(serialised));
            } else {
                // a helper that takes the value as Object: the own types its callers in the class hand to it
                for (final CallSite caller : calls) {
                    if (caller.owner().equals(self) && caller.name().equals(site.method())) {
                        caller.arguments().stream().map(CallSite.Argument::type)
                            .filter(argument -> argument != null && code.find(argument).isPresent())
                            .forEach(argument -> byMethod.computeIfAbsent(caller.method(),
                                ignored -> new LinkedHashSet<>()).add(TypeRef.of(argument)));
                    }
                }
            }
        }
        final TypeRef ref = TypeRef.of(type.getName());
        return byMethod.entrySet().stream()
            .map(entry -> new Serialization(ref, entry.getKey(), List.copyOf(entry.getValue()))).toList();
    }

    private List<MessageChannel> channels(final Function<JavaTechnology, List<MessageChannel>> question) {
        final Set<MessageChannel> result = new LinkedHashSet<>();
        technologies.forEach(technology -> result.addAll(ask(technology, question)));
        return new ArrayList<>(result);
    }

    /**
     * Orders the channels of several technologies by the methods of the class, as the code declares them; channels
     * of the class as a whole come first.
     */
    private static List<MessageChannel> inMethodOrder(final JavaType type, final List<MessageChannel> channels) {
        final List<String> methods = type.methods().stream().map(JavaMethod::name).toList();
        final List<MessageChannel> result = new ArrayList<>(channels);
        result.sort(Comparator.comparingInt(channel -> channel.method() == null ? -1
            : methods.indexOf(channel.method())));
        return result;
    }

    // -------------------------------------------------------------------------------------------- database

    Optional<EntityMapping> entity(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return first(technology -> technology.entity(wrapped, code));
    }

    Optional<TypeDescription> managedEntity(final TypeDescription repository) {
        final JavaType wrapped = type(repository);
        return first(technology -> technology.managedEntity(wrapped, code)).map(BytecodeModel::description);
    }

    boolean repository(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return any(technology -> technology.repository(wrapped, code));
    }

    Optional<Access> databaseAccess(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return first(technology -> technology.databaseAccess(wrapped, code));
    }

    Optional<String> databaseCall(final String owner, final String method) {
        return first(technology -> technology.databaseCall(owner, method));
    }

    // --------------------------------------------------------------------------------------------- mappers

    boolean mapperAnnotated(final TypeDescription type) {
        final JavaType wrapped = type(type);
        return any(technology -> technology.mapper(wrapped));
    }

    List<String> mapperUses(final TypeDescription mapper) {
        final JavaType wrapped = type(mapper);
        final List<String> result = new ArrayList<>();
        technologies.forEach(technology -> ask(technology, it -> it.mapperUses(wrapped)).stream()
            .filter(name -> !result.contains(name)).forEach(result::add));
        return result;
    }

    boolean mappingTarget(final ParameterDescription parameter) {
        final var wrapped = BytecodeModel.parameter(parameter);
        return any(technology -> technology.mappingTarget(wrapped));
    }

    // ------------------------------------------------------------------------------------- missing classes

    /**
     * Checks whether a type is one some technology recognises interfaces by.
     *
     * @param name binary or simple name, as a compiler reports a missing type
     * @return {@code true} for such a type
     */
    boolean recognisesInterfaces(final String name) {
        return recognises(technologies, name);
    }

    /**
     * Checks whether a type is one of the technologies recognises interfaces by.
     *
     * @param technologies the technologies
     * @param name         binary or simple name
     * @return {@code true} for such a type
     */
    static boolean recognises(final List<JavaTechnology> technologies, final String name) {
        return technologies.stream().flatMap(technology -> technology.recognisedTypes().stream())
            .anyMatch(known -> known.equals(name) || known.endsWith("." + name));
    }

    // --------------------------------------------------------------------------------------------- helpers

    /**
     * Returns the elements two technologies described differently so far; the description of the first counts.
     *
     * @return the differing descriptions
     */
    List<FactConflict> conflicts() {
        return List.copyOf(conflicts);
    }

    private boolean any(final Predicate<JavaTechnology> question) {
        return technologies.stream().anyMatch(technology -> ask(technology, question::test));
    }

    private <T> Optional<T> first(final Function<JavaTechnology, Optional<T>> question) {
        for (final JavaTechnology technology : technologies) {
            final Optional<T> answer = ask(technology, question);
            if (answer.isPresent()) {
                return answer;
            }
        }
        return Optional.empty();
    }

    /**
     * Merges the operations of all technologies: equal ones once; an operation a later technology gives another
     * endpoint than an earlier one is left out and noted as a conflict.
     */
    private List<Operation> merged(final String type, final Function<JavaTechnology, List<Operation>> question) {
        final List<Operation> result = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        final Map<String, String> owners = new LinkedHashMap<>();
        final Map<String, Set<String>> endpoints = new LinkedHashMap<>();
        for (final JavaTechnology technology : technologies) {
            final String id = technology.describe().id();
            for (final Operation operation : ask(technology, question)) {
                // endpoints of a generated interface share the path of the class until the description completes them
                final String key = operation.http() == null ? operation.name()
                    : operation.http().generated() ? operation.http().method() + " " + operation.name()
                        : operation.http().method() + " " + operation.http().path();
                final String owner = owners.putIfAbsent(operation.name(), id);
                if (owner != null && !owner.equals(id) && operation.http() != null
                    && !endpoints.get(operation.name()).contains(key)) {
                    conflicts.add(new FactConflict(TypeRef.of(type), operation.name(), String.join(", ",
                        endpoints.get(operation.name())), owner, key, id));
                    continue;
                }
                endpoints.computeIfAbsent(operation.name(), name -> new LinkedHashSet<>()).add(key);
                if (seen.add(key)) {
                    result.add(operation);
                }
            }
        }
        return result;
    }

    /**
     * Asks one technology; an exception of the technology ends the run with its identifier and the cause.
     */
    private static <T> T ask(final JavaTechnology technology, final Function<JavaTechnology, T> question) {
        try {
            return question.apply(technology);
        } catch (final ExtensionException e) {
            throw e;
        } catch (final RuntimeException e) {
            throw new ExtensionException("extension " + technology.describe().id() + " failed: "
                + (e.getMessage() == null ? e.getClass().getName() : e.getMessage()), e);
        }
    }
}
