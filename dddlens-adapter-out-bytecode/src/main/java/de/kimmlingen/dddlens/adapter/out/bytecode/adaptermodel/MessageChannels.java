package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.CallSites.Site;
import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.CallSites.Value;
import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.FrameworkCatalog.Listener;
import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.FrameworkCatalog.Sender;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Recognises the message channels of an application: receivers from listener annotations (Spring JMS, Kafka,
 * RabbitMQ) and message driven beans, senders from calls of the sending methods of the messaging templates and
 * producers. The name of a channel comes from the annotation, from a constant argument of the call or from the
 * {@code @Resource} lookup of an injected destination; otherwise the channel stays without name.
 */
final class MessageChannels {

    private final CodeTypes code;
    private final CallSiteCache calls;

    /**
     * Creates the reader.
     *
     * @param code      own types and class path
     * @param calls     calls and constants of the classes
     */
    MessageChannels(final CodeTypes code, final CallSiteCache calls) {
        this.code = code;
        this.calls = calls;
    }

    /**
     * Reads the channels a class receives from.
     *
     * @param type the class
     * @return the channels; empty if the class receives nothing
     */
    List<MessageChannel> received(final TypeDescription type) {
        if (type.isInterface() || type.isAbstract()) {
            return List.of();
        }
        final Set<MessageChannel> result = new LinkedHashSet<>();
        final TypeRef ref = TypeRef.of(type.getName());
        for (final String name : FrameworkCatalog.MESSAGE_DRIVEN) {
            AdapterTypes.annotation(type, name).ifPresent(bean -> result.add(new MessageChannel(
                destination(bean).orElse(null), Technology.JMS, Flow.IN, ref, "onMessage")));
        }
        for (final MethodDescription method : methods(type)) {
            for (final Listener listener : FrameworkCatalog.LISTENERS) {
                final Optional<AnnotationDescription> annotation = AdapterTypes.annotation(method,
                    listener.annotation());
                if (annotation.isEmpty()) {
                    continue;
                }
                final List<String> names = WebEndpoints.texts(annotation.get(), listener.destination());
                if (names.isEmpty()) {
                    result.add(new MessageChannel(null, listener.technology(), Flow.IN, ref, method.getName()));
                }
                names.forEach(name -> result.add(new MessageChannel(name, listener.technology(), Flow.IN, ref,
                    method.getName())));
            }
        }
        return new ArrayList<>(result);
    }

    /**
     * Reads the channels a class sends to.
     *
     * @param type the class
     * @return the channels; empty if the class sends nothing
     */
    List<MessageChannel> sent(final TypeDescription type) {
        if (type.isInterface()) {
            return List.of();
        }
        final Set<MessageChannel> result = new LinkedHashSet<>();
        final TypeRef ref = TypeRef.of(type.getName());
        for (final Site site : calls.sites(type.getName())) {
            for (final Sender sender : FrameworkCatalog.SENDERS) {
                if (site.owner().startsWith(sender.type()) && sender.methods().contains(site.name())) {
                    result.add(new MessageChannel(name(type, sender.technology(), site).orElse(null),
                        sender.technology(), Flow.OUT, ref, site.method()));
                    break;
                }
            }
        }
        return new ArrayList<>(result);
    }

    /**
     * Name of the destination of a sending call: the first argument as constant or injected destination; for
     * RabbitMQ the routing key if the exchange is the default one.
     */
    private Optional<String> name(final TypeDescription type, final Technology technology, final Site site) {
        if (site.arguments().isEmpty()) {
            return Optional.empty();
        }
        final Value first = site.arguments().getFirst();
        if (technology == Technology.RABBIT && site.arguments().size() >= 3 && first.constant()
            && first.text().isBlank()) {
            return text(site.arguments().get(1));
        }
        if (first.constant()) {
            return text(first);
        }
        if (first.field() != null) {
            return resource(type, first.field());
        }
        return Optional.empty();
    }

    private static Optional<String> text(final Value value) {
        return value.constant() && !value.text().isBlank() ? Optional.of(value.text().strip()) : Optional.empty();
    }

    /**
     * Name of an injected destination: the {@code lookup}, {@code mappedName} or {@code name} of its
     * {@code @Resource}.
     */
    private Optional<String> resource(final TypeDescription type, final String field) {
        final String name = field.substring(field.lastIndexOf('.') + 1);
        for (final FieldDescription candidate : allFields(type)) {
            if (!candidate.getName().equals(name)) {
                continue;
            }
            for (final String annotation : FrameworkCatalog.RESOURCES) {
                final Optional<AnnotationDescription> resource = AdapterTypes.annotation(candidate, annotation);
                if (resource.isPresent()) {
                    for (final String property : FrameworkCatalog.RESOURCE_NAMES) {
                        final Optional<String> value = AdapterTypes.text(resource.get(), property);
                        if (value.isPresent()) {
                            return value;
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    private List<FieldDescription> allFields(final TypeDescription type) {
        final List<FieldDescription> fields = new ArrayList<>(code.instanceFields(type));
        try {
            type.getDeclaredFields().stream().filter(FieldDescription::isStatic).forEach(fields::add);
        } catch (final IllegalStateException e) {
            // Fields of types outside the class path are left out.
        }
        return fields;
    }

    /**
     * Destination of a message driven bean: from its activation configuration or its {@code mappedName}.
     */
    private static Optional<String> destination(final AnnotationDescription bean) {
        try {
            final Object value = bean.getValue("activationConfig").resolve();
            if (value instanceof AnnotationDescription[] properties) {
                for (final String wanted : FrameworkCatalog.ACTIVATION_DESTINATIONS) {
                    for (final AnnotationDescription property : properties) {
                        if (AdapterTypes.text(property, "propertyName").filter(wanted::equals).isPresent()) {
                            final Optional<String> name = AdapterTypes.text(property, "propertyValue");
                            if (name.isPresent()) {
                                return name;
                            }
                        }
                    }
                }
            }
        } catch (final IllegalArgumentException | IllegalStateException e) {
            // No activation configuration.
        }
        return AdapterTypes.text(bean, "mappedName");
    }

    private static List<MethodDescription> methods(final TypeDescription type) {
        try {
            return type.getDeclaredMethods().stream().filter(method -> method.isMethod() && !method.isSynthetic())
                .map(MethodDescription.class::cast).toList();
        } catch (final IllegalStateException e) {
            return List.of();
        }
    }
}
