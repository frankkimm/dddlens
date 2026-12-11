package de.kimmlingen.dddlens.adapter.out.java.rabbitmq;

import de.kimmlingen.dddlens.adapter.out.java.api.CallSite;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaAnnotation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaMethod;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.adapter.out.java.api.Listeners;
import de.kimmlingen.dddlens.adapter.out.java.api.Senders;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.Destination;
import de.kimmlingen.dddlens.domain.adapter.Destination.Distribution;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.model.TypeRef;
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
 * RabbitMQ through Spring AMQP: listeners and templates. On the default exchange (an empty first argument) the
 * routing key, the second argument, names the queue.
 */
public class RabbitMqTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-rabbitmq";

    private static final Technology RABBIT = Technology.ofLabel("rabbit");

    private static final String LISTENER = "org.springframework.amqp.rabbit.annotation.RabbitListener";

    private static final String HANDLER = "org.springframework.amqp.rabbit.annotation.RabbitHandler";

    private static final String[] SENDING = {"send", "convertAndSend", "convertSendAndReceive"};

    private static final Listeners LISTENERS = Listeners.annotation(LISTENER, "queues")
        .handlers(HANDLER);

    private static final Senders SENDERS = Senders.calls("org/springframework/amqp/rabbit/core/RabbitTemplate", SENDING)
        .and("org/springframework/amqp/core/AmqpTemplate", SENDING)
        .and("org/springframework/amqp/rabbit/core/RabbitOperations", SENDING)
        .injected(List.of("jakarta.annotation.Resource", "javax.annotation.Resource"),
            List.of("lookup", "mappedName", "name"))
        .destinationArgument(RabbitMqTechnology::routingKey);

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public RabbitMqTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    /**
     * {@inheritDoc}. Besides the queues it names, a listener receives through the bindings it declares: from the
     * exchange of each binding, its queue being the subscription, so that it meets the senders to that exchange; and
     * from the queues it declares, on the default exchange.
     */
    @Override
    public List<MessageChannel> received(final JavaType type, final JavaCode code) {
        if (type.isInterface() || type.isAbstract()) {
            return List.of();
        }
        final Set<MessageChannel> result = new LinkedHashSet<>();
        final List<MessageChannel> named = LISTENERS.read(type, RABBIT);
        final TypeRef ref = TypeRef.of(type.name());
        final Optional<JavaAnnotation> onClass = type.annotation(LISTENER);
        for (final JavaMethod method : type.methods()) {
            method.annotation(LISTENER).or(() -> onClass.filter(found -> method.annotation(HANDLER).isPresent()))
                .ifPresent(listener -> {
                final List<MessageChannel> declared = new ArrayList<>();
                for (final JavaAnnotation binding : listener.nestedList("bindings")) {
                    final String exchange = binding.nested("exchange").flatMap(found -> name(found)).orElse(null);
                    final String queue = binding.nested("value").flatMap(found -> name(found)).orElse(null);
                    if (exchange != null) {
                        declared.add(MessageChannel.of(exchange, RABBIT, Flow.IN, ref, method.name())
                            .withDestination(new Destination(exchange,
                                Map.of(ConfigurationValue.DEFAULT_PROFILE, Distribution.PUBLISH_SUBSCRIBE), queue)));
                    } else if (queue != null) {
                        declared.add(MessageChannel.of(queue, RABBIT, Flow.IN, ref, method.name()));
                    }
                }
                listener.nestedList("queuesToDeclare").forEach(queue -> name(queue).ifPresent(found -> declared
                    .add(MessageChannel.of(found, RABBIT, Flow.IN, ref, method.name()))));
                named.stream().filter(channel -> channel.method().equals(method.name())
                    && (channel.named() || declared.isEmpty())).forEach(result::add);
                result.addAll(declared);
            });
        }
        return new ArrayList<>(result);
    }

    /** The name of a declared queue or exchange: {@code name}, or {@code value} where it is the alias. */
    private static Optional<String> name(final JavaAnnotation declaration) {
        return declaration.text("name").filter(text -> !text.isBlank())
            .or(() -> declaration.text("value").filter(text -> !text.isBlank())).map(String::strip);
    }

    @Override
    public List<MessageChannel> sent(final JavaType type, final JavaCode code) {
        return SENDERS.read(type, code, RABBIT);
    }

    @Override
    public Set<String> recognisedTypes() {
        return Set.of(LISTENER, "org.springframework.amqp.rabbit.core.RabbitTemplate",
            "org.springframework.amqp.core.AmqpTemplate", "org.springframework.amqp.rabbit.core.RabbitOperations");
    }

    /**
     * The argument that names the queue: on the default exchange (an empty first argument of three or more) the
     * routing key, otherwise the first.
     */
    private static int routingKey(final CallSite site) {
        final CallSite.Argument first = site.arguments().getFirst();
        return site.arguments().size() >= 3 && first.constant() && first.text().isBlank() ? 1 : 0;
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("org.springframework.amqp", LibraryGroup.MESSAGING)
            .library("com.rabbitmq", LibraryGroup.MESSAGING);
    }
}
