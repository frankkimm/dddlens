package de.kimmlingen.dddlens.adapter.out.java.smallrye;

import de.kimmlingen.dddlens.adapter.out.java.api.CallSite;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaAnnotation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaField;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaMethod;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaParameter;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTypeRef;
import de.kimmlingen.dddlens.adapter.out.java.settings.ApplicationSettingsAdapter;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * SmallRye Reactive Messaging, also through Quarkus Messaging: methods that receive ({@code @Incoming}) or send
 * ({@code @Outgoing}) and senders through an injected {@code Emitter} or {@code MutinyEmitter} ({@code @Channel}).
 * The name of a channel is its logical name; its address, topic or queue and its connector come from
 * {@code mp.messaging.incoming|outgoing.<channel>.*} of the configuration files, the logical name being the address
 * without them. A channel received and sent in the application without connector connects it with itself and is no
 * channel to the outside.
 */
public class SmallRyeTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-smallrye";

    private static final String INCOMING = "org.eclipse.microprofile.reactive.messaging.Incoming";
    private static final String OUTGOING = "org.eclipse.microprofile.reactive.messaging.Outgoing";
    private static final List<String> CHANNEL = List.of("org.eclipse.microprofile.reactive.messaging.Channel",
        "io.smallrye.reactive.messaging.annotations.Channel");
    private static final Set<String> EMITTERS = Set.of("org.eclipse.microprofile.reactive.messaging.Emitter",
        "io.smallrye.reactive.messaging.MutinyEmitter", "io.smallrye.reactive.messaging.annotations.Emitter");
    private static final Set<String> SENDING = Set.of("send", "sendAndAwait", "sendAndForget", "sendMessage",
        "sendMessageAndAwait", "sendMessageAndForget");
    private static final List<String> ADDRESS_KEYS = List.of("address", "topic", "queue", "destination");
    private static final String PREFIX = "mp.messaging.";
    private static final String CONNECTOR_PREFIX = "smallrye-";
    private static final Technology FALLBACK = Technology.ofLabel("smallrye");
    /** Wrappers whose type argument is the message, e.g. {@code Message<OrderPlaced>} or {@code Multi<…>}. */
    private static final Set<String> WRAPPERS = Set.of("org.eclipse.microprofile.reactive.messaging.Message",
        "io.smallrye.mutiny.Multi", "io.smallrye.mutiny.Uni", "java.util.concurrent.CompletionStage",
        "org.reactivestreams.Publisher", "java.util.concurrent.Flow$Publisher");

    private final Function<List<Path>, Map<String, ConfigurationValue>> settings;
    /** Configuration and channels connected inside, per analysed code; forgotten with the code. */
    private final Map<JavaCode, Known> known = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public SmallRyeTechnology() {
        this(entries -> new ApplicationSettingsAdapter().read(new AnalysisInput(entries, List.of())));
    }

    /**
     * Creates the technology with another source of the configuration.
     *
     * @param settings the keys of the configuration files below the entries of the application
     */
    public SmallRyeTechnology(final Function<List<Path>, Map<String, ConfigurationValue>> settings) {
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public List<MessageChannel> received(final JavaType type, final JavaCode code) {
        final List<MessageChannel> result = new ArrayList<>();
        if (!messaging(type, code)) {
            return result;
        }
        for (final JavaMethod method : type.methods()) {
            method.annotation(INCOMING).ifPresent(annotation -> names(annotation).forEach(name -> channel(code,
                Flow.IN, name, type, method.name()).map(channel -> channel.withMessageTypes(
                    method.parameters().isEmpty() ? List.of() : messages(method.parameters().getFirst().type(),
                        code))).ifPresent(result::add)));
        }
        return result;
    }

    @Override
    public List<MessageChannel> sent(final JavaType type, final JavaCode code) {
        final List<MessageChannel> result = new ArrayList<>();
        if (!messaging(type, code)) {
            return result;
        }
        for (final JavaMethod method : type.methods()) {
            method.annotation(OUTGOING).ifPresent(annotation -> names(annotation).forEach(name -> channel(code,
                Flow.OUT, name, type, method.name()).map(channel -> channel.withMessageTypes(messages(
                    method.returnType(), code))).ifPresent(result::add)));
        }
        final Map<String, String> emitters = emitters(type, code);
        if (emitters.isEmpty()) {
            return result;
        }
        final Set<String> used = new LinkedHashSet<>();
        for (final CallSite site : code.calls(type)) {
            if (!SENDING.contains(site.name()) || site.receiver() == null || site.receiver().field() == null) {
                continue;
            }
            final String field = site.receiver().field();
            final String name = emitters.get(field.substring(field.lastIndexOf('.') + 1));
            if (name == null) {
                continue;
            }
            used.add(name);
            final List<TypeRef> types = site.arguments().isEmpty() || site.arguments().getFirst().type() == null
                || !code.own(site.arguments().getFirst().type()) ? List.of()
                    : List.of(TypeRef.of(site.arguments().getFirst().type()));
            channel(code, Flow.OUT, name, type, site.method()).map(channel -> channel.withMessageTypes(types))
                .ifPresent(result::add);
        }
        // an emitter whose sending calls the code does not show still sends from the class as a whole
        emitters.values().stream().filter(name -> !used.contains(name)).distinct().forEach(name -> channel(code,
            Flow.OUT, name, type, null).ifPresent(result::add));
        return result;
    }

    @Override
    public Set<String> recognisedTypes() {
        final Set<String> types = new LinkedHashSet<>(List.of(INCOMING, OUTGOING));
        types.addAll(CHANNEL);
        types.addAll(EMITTERS);
        return types;
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("io.smallrye.reactive", LibraryGroup.MESSAGING)
            .library("org.eclipse.microprofile.reactive.messaging", LibraryGroup.MESSAGING);
    }

    /** The logical names an annotation gives, without blank ones. */
    private static List<String> names(final JavaAnnotation annotation) {
        return annotation.texts("value").stream().filter(name -> name != null && !name.isBlank()).map(String::strip)
            .toList();
    }

    /**
     * {@inheritDoc}. An emitter with {@code @Channel} is configured by the block of its channel,
     * {@code ${mp.messaging.outgoing.<channel>}}.
     */
    @Override
    public Optional<String> configuredValue(final JavaField field) {
        return emitter(field.type()) ? channelBlock(field.annotation(CHANNEL)) : Optional.empty();
    }

    /**
     * {@inheritDoc}. An emitter parameter with {@code @Channel} is configured by the block of its channel, so that
     * the field it is set to carries it, too.
     */
    @Override
    public Optional<String> configuredValue(final JavaParameter parameter) {
        return emitter(parameter.type()) ? channelBlock(parameter.annotation(CHANNEL)) : Optional.empty();
    }

    private static Optional<String> channelBlock(final Optional<JavaAnnotation> annotation) {
        return annotation.flatMap(channel -> names(channel).stream().findFirst())
            .map(name -> "${" + PREFIX + "outgoing." + name + "}");
    }

    /**
     * The fields of a type that hold an emitter, by name, with the logical name of their channel: annotated
     * themselves or set from an annotated constructor parameter.
     */
    private static Map<String, String> emitters(final JavaType type, final JavaCode code) {
        final Map<String, String> result = new LinkedHashMap<>();
        final String block = "${" + PREFIX + "outgoing.";
        for (final JavaField field : type.instanceFields()) {
            if (emitter(field.type())) {
                code.configuredValue(field).filter(value -> value.startsWith(block) && value.endsWith("}"))
                    .ifPresent(value -> result.put(field.name(), value.substring(block.length(),
                        value.length() - 1)));
            }
        }
        return result;
    }

    private static boolean emitter(final JavaTypeRef type) {
        return type != null && EMITTERS.contains(type.name());
    }

    /** The own types of the messages of a parameter or result, also inside {@code Message}, {@code Multi} etc. */
    private static List<TypeRef> messages(final JavaTypeRef type, final JavaCode code) {
        if (type == null || type.basic()) {
            return List.of();
        }
        if (WRAPPERS.contains(type.name())) {
            return type.arguments().isEmpty() ? List.of() : messages(type.arguments().getFirst(), code);
        }
        return code.own(type.name()) ? List.of(TypeRef.of(type.name())) : List.of();
    }

    /**
     * The channel of a logical name in a direction, with its address from the configuration and the technology of
     * its connector; empty for a channel the application connects with itself.
     */
    private Optional<MessageChannel> channel(final JavaCode code, final Flow flow, final String name,
            final JavaType type, final String method) {
        final Known found = known.computeIfAbsent(code, ignored -> {
            final Map<String, ConfigurationValue> read = settings.apply(List.copyOf(code.entries()));
            return new Known(read, internal(code, read));
        });
        final Map<String, ConfigurationValue> configuration = found.configuration();
        if (found.internal().contains(name)) {
            return Optional.empty();
        }
        final String direction = PREFIX + (flow == Flow.IN ? "incoming." : "outgoing.") + name + ".";
        final ConfigurationValue address = ADDRESS_KEYS.stream().map(key -> configuration.get(direction + key))
            .filter(Objects::nonNull).findFirst()
            .orElseGet(() -> new ConfigurationValue(direction + ADDRESS_KEYS.getFirst(),
                Map.of(ConfigurationValue.DEFAULT_PROFILE, name)));
        final Technology technology = Optional.ofNullable(configuration.get(direction + "connector"))
            .flatMap(connector -> connector.fixedValues().stream().findFirst()).map(SmallRyeTechnology::technology)
            .orElse(FALLBACK);
        return Optional.of(new MessageChannel(name, technology, flow, TypeRef.of(type.name()), method)
            .withConfiguration(address));
    }

    /** The technology of a connector, e.g. {@code kafka} for {@code smallrye-kafka}. */
    private static Technology technology(final String connector) {
        final String label = connector.toLowerCase(Locale.ROOT).startsWith(CONNECTOR_PREFIX)
            ? connector.substring(CONNECTOR_PREFIX.length()) : connector;
        final Technology technology = Technology.ofLabel(label);
        return technology == Technology.UNKNOWN ? FALLBACK : technology;
    }

    /** Whether the class file of a type names Reactive Messaging at all; the others are not read further. */
    private static boolean messaging(final JavaType type, final JavaCode code) {
        return code.classFileContains(type, "reactive/messaging/");
    }

    /**
     * The logical names both received and sent in the application whose directions both lack a connector: the
     * application connects them with itself.
     */
    private static Set<String> internal(final JavaCode code, final Map<String, ConfigurationValue> configuration) {
        final Set<String> incoming = new LinkedHashSet<>();
        final Set<String> outgoing = new LinkedHashSet<>();
        for (final JavaType type : code.types()) {
            if (!messaging(type, code)) {
                continue;
            }
            for (final JavaMethod method : type.methods()) {
                method.annotation(INCOMING).ifPresent(annotation -> incoming.addAll(names(annotation)));
                method.annotation(OUTGOING).ifPresent(annotation -> outgoing.addAll(names(annotation)));
            }
            emitters(type, code).values().forEach(outgoing::add);
        }
        final Set<String> result = new LinkedHashSet<>();
        for (final String name : incoming) {
            if (outgoing.contains(name) && !configuration.containsKey(PREFIX + "incoming." + name + ".connector")
                && !configuration.containsKey(PREFIX + "outgoing." + name + ".connector")) {
                result.add(name);
            }
        }
        return result;
    }

    /**
     * What is known of an analysed code.
     *
     * @param configuration the keys of its configuration files
     * @param internal      the logical names it connects with itself
     */
    private record Known(Map<String, ConfigurationValue> configuration, Set<String> internal) {
    }
}
