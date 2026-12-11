package de.kimmlingen.dddlens.adapter.out.java.api;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Building block for technologies that send messages by calling methods of their templates or producers. The name
 * of the destination is the first argument as constant or, by default, the name an injected destination carries
 * in its resource annotation; a technology may name it otherwise.
 */
public final class Senders {

    private final Map<String, Set<String>> types;
    private final List<String> resources;
    private final List<String> resourceNames;
    private final Function<CallSite, Optional<String>> naming;
    private final ToIntFunction<CallSite> argument;

    private Senders(final Map<String, Set<String>> types, final List<String> resources,
            final List<String> resourceNames, final Function<CallSite, Optional<String>> naming,
            final ToIntFunction<CallSite> argument) {
        this.types = types;
        this.resources = resources;
        this.resourceNames = resourceNames;
        this.naming = naming;
        this.argument = argument;
    }

    /**
     * Describes a sending type and its sending methods.
     *
     * @param type    prefix of the internal name, e.g. {@code org/example/Template}
     * @param methods sending methods
     * @return the building block
     */
    public static Senders calls(final String type, final String... methods) {
        final Map<String, Set<String>> types = new LinkedHashMap<>();
        types.put(type, Set.of(methods));
        return new Senders(types, List.of(), List.of(), site -> Optional.empty(), site -> 0);
    }

    /**
     * Adds a sending type.
     *
     * @param type    prefix of the internal name
     * @param methods sending methods
     * @return a new building block with the type
     */
    public Senders and(final String type, final String... methods) {
        final Map<String, Set<String>> more = new LinkedHashMap<>(types);
        more.put(type, Set.of(methods));
        return new Senders(more, resources, resourceNames, naming, argument);
    }

    /**
     * Names injected destinations: the annotations of the field and their properties that name it, in order of
     * preference.
     *
     * @param annotations binary names of the resource annotations
     * @param names       properties that name the resource
     * @return a new building block that reads injected destinations
     */
    public Senders injected(final List<String> annotations, final List<String> names) {
        return new Senders(types, List.copyOf(annotations), List.copyOf(names), naming, argument);
    }

    /**
     * Names the destination of a call before the default rules, e.g. by the routing key of a call on the default
     * exchange.
     *
     * @param rule name of the destination; empty to apply the default rules
     * @return a new building block with the rule
     */
    public Senders naming(final Function<CallSite, Optional<String>> rule) {
        return new Senders(types, resources, resourceNames, rule, argument);
    }

    /**
     * Tells which argument of a call names the destination, e.g. the routing key of a call on the default exchange;
     * the default rules then apply to that argument: a constant, an injected resource or a configured field.
     *
     * @param rule index of the argument; {@code 0} by default
     * @return a new building block with the rule
     */
    public Senders destinationArgument(final ToIntFunction<CallSite> rule) {
        return new Senders(types, resources, resourceNames, naming, rule);
    }

    /**
     * Reads the channels a class sends to through the described types.
     *
     * @param type       the class
     * @param code       the code of the application
     * @param technology the technology of the channels
     * @return the channels in order of the calls; empty for interfaces
     */
    public List<MessageChannel> read(final JavaType type, final JavaCode code, final Technology technology) {
        if (type.isInterface()) {
            return List.of();
        }
        final Map<MessageChannel, Set<TypeRef>> result = new LinkedHashMap<>();
        final TypeRef ref = TypeRef.of(type.name());
        final List<CallSite> calls = code.calls(type);
        for (final CallSite site : calls) {
            for (final Map.Entry<String, Set<String>> sender : types.entrySet()) {
                if (site.owner().startsWith(sender.getKey()) && sender.getValue().contains(site.name())) {
                    result.computeIfAbsent(MessageChannel.of(name(type, site, code).orElse(null), technology,
                        Flow.OUT, ref, site.method()), ignored -> new LinkedHashSet<>())
                        .addAll(messageTypes(site, calls, code));
                    break;
                }
            }
        }
        final List<MessageChannel> channels = new ArrayList<>();
        result.forEach((channel, messages) -> channels.add(messages.isEmpty() ? channel
            : channel.withMessageTypes(List.copyOf(messages))));
        return channels;
    }

    /**
     * The types of the messages a sending call sends, as far as the code shows them: the own types passed to the call
     * besides the destination, and the own types the same method serialises, e.g. into the text it sends.
     */
    private Set<TypeRef> messageTypes(final CallSite site, final List<CallSite> calls, final JavaCode code) {
        final Set<TypeRef> result = new LinkedHashSet<>();
        final int destination = argument.applyAsInt(site);
        for (int index = 0; index < site.arguments().size(); index++) {
            final String passed = site.arguments().get(index).type();
            if (index != destination && passed != null && code.find(passed).isPresent()) {
                result.add(TypeRef.of(passed));
            }
        }
        for (final CallSite other : calls) {
            if (other.method().equals(site.method()) && code.serializes(other) && !other.arguments().isEmpty()) {
                final String serialised = other.arguments().getFirst().type();
                if (serialised != null && code.find(serialised).isPresent()) {
                    result.add(TypeRef.of(serialised));
                }
            }
        }
        return result;
    }

    /**
     * Tells whether a call is one of the described sending calls.
     *
     * @param site the call
     * @return {@code true} if it sends
     */
    public boolean sends(final CallSite site) {
        return types.entrySet().stream()
            .anyMatch(sender -> site.owner().startsWith(sender.getKey()) && sender.getValue().contains(site.name()));
    }

    /**
     * Name of the destination of a call: by the rule of the technology, a constant, the resource name of an
     * injected field or the configuration key a field is injected with, as placeholder {@code ${key}}.
     */
    private Optional<String> name(final JavaType type, final CallSite site, final JavaCode code) {
        if (site.arguments().isEmpty()) {
            return Optional.empty();
        }
        final Optional<String> named = naming.apply(site);
        if (named.isPresent()) {
            return named;
        }
        final int index = argument.applyAsInt(site);
        final CallSite.Argument destination = site.arguments()
            .get(index >= 0 && index < site.arguments().size() ? index : 0);
        if (destination.constant()) {
            return Optional.ofNullable(destination.nonBlankText());
        }
        if (destination.field() != null) {
            return field(type, destination.field()).flatMap(field -> resource(field)
                .or(() -> code.configuredValue(field)));
        }
        return Optional.empty();
    }

    private static Optional<JavaField> field(final JavaType type, final String field) {
        final String name = field.substring(field.lastIndexOf('.') + 1);
        final List<JavaField> fields = new ArrayList<>(type.instanceFields());
        fields.addAll(type.staticFields());
        return fields.stream().filter(candidate -> candidate.name().equals(name)).findFirst();
    }

    private Optional<String> resource(final JavaField field) {
        for (final String annotation : resources) {
            final Optional<JavaAnnotation> resource = field.annotation(annotation);
            if (resource.isPresent()) {
                for (final String property : resourceNames) {
                    final Optional<String> value = resource.get().text(property);
                    if (value.isPresent()) {
                        return value;
                    }
                }
            }
        }
        return Optional.empty();
    }
}
