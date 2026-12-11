package de.kimmlingen.dddlens.adapter.out.java.jms;

import de.kimmlingen.dddlens.adapter.out.java.api.Creation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaAnnotation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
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
import java.util.Optional;
import java.util.Set;

/**
 * Jakarta and Java Messaging, also through Spring JMS: listeners, message driven beans, templates and producers, and
 * destinations injected with {@code @Resource}.
 */
public class JmsTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-jms";

    private static final Technology JMS = Technology.ofLabel("jms");

    private static final String LISTENER = "org.springframework.jms.annotation.JmsListener";
    /** Between address and queue in a fully qualified queue name of a broker such as Artemis. */
    private static final String QUEUE_SEPARATOR = "::";

    private static final List<String> MESSAGE_DRIVEN = List.of("jakarta.ejb.MessageDriven",
        "javax.ejb.MessageDriven");

    private static final List<String> ACTIVATION_DESTINATIONS = List.of("destinationLookup", "destination",
        "destinationName");

    /** Annotations of injected resources such as destinations, and the properties that name them. */
    static final List<String> RESOURCES = List.of("jakarta.annotation.Resource", "javax.annotation.Resource");

    static final List<String> RESOURCE_NAMES = List.of("lookup", "mappedName", "name");

    private static final String[] SENDING = {"send", "convertAndSend", "sendAndReceive", "convertSendAndReceive"};

    private static final Listeners LISTENERS = Listeners.annotation(LISTENER, "destination");

    private static final Senders SENDERS = Senders.calls("org/springframework/jms/core/JmsTemplate", SENDING)
        .and("org/springframework/jms/core/JmsOperations", SENDING)
        .and("jakarta/jms/JMSProducer", "send").and("javax/jms/JMSProducer", "send")
        .and("jakarta/jms/MessageProducer", "send").and("javax/jms/MessageProducer", "send")
        .injected(RESOURCES, RESOURCE_NAMES);

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public JmsTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public Set<String> valueFactories() {
        final Set<String> factories = new LinkedHashSet<>();
        for (final String api : List.of("jakarta/jms/", "javax/jms/")) {
            for (final String owner : List.of("JMSContext", "Session", "QueueSession", "TopicSession")) {
                factories.add(api + owner + "#createQueue");
                factories.add(api + owner + "#createTopic");
            }
        }
        factories.add("org/apache/activemq/artemis/api/jms/ActiveMQJMSClient#createQueue");
        factories.add("org/apache/activemq/artemis/api/jms/ActiveMQJMSClient#createTopic");
        for (final String owner : List.of("org/apache/activemq/artemis/jms/client/", "org/apache/activemq/command/")) {
            factories.add(owner + "ActiveMQQueue#<init>");
            factories.add(owner + "ActiveMQTopic#<init>");
        }
        return factories;
    }

    /**
     * {@inheritDoc}. A receiver may name its queue below the address as fully qualified queue name
     * {@code address::queue}; the address then assigns the channel, the queue is its subscription.
     */
    @Override
    public List<MessageChannel> received(final JavaType type, final JavaCode code) {
        if (type.isInterface() || type.isAbstract()) {
            return List.of();
        }
        final Set<MessageChannel> result = new LinkedHashSet<>();
        final TypeRef ref = TypeRef.of(type.name());
        for (final String name : MESSAGE_DRIVEN) {
            type.annotation(name).ifPresent(bean -> result.add(MessageChannel.of(destination(bean).orElse(null), JMS,
                Flow.IN, ref, "onMessage")));
        }
        result.addAll(LISTENERS.read(type, JMS));
        return result.stream().map(JmsTechnology::qualified).toList();
    }

    /** The channel with the separator of fully qualified queue names. */
    private static MessageChannel qualified(final MessageChannel channel) {
        final Destination destination = channel.destination();
        return channel.withDestination(destination == null ? Destination.qualified(QUEUE_SEPARATOR)
            : new Destination(destination.address(), destination.distribution(), destination.subscription(),
                destination.choice(), QUEUE_SEPARATOR));
    }

    /**
     * {@inheritDoc}. A sending method that creates its destination as queue or topic tells the distribution: a queue
     * hands each message to one receiver, a topic to every subscription. Depends the creation on a comparison of a
     * configured field with an enum constant, the distribution depends on the value of that key per profile.
     */
    @Override
    public List<MessageChannel> sent(final JavaType type, final JavaCode code) {
        final List<MessageChannel> channels = SENDERS.read(type, code, JMS);
        final List<Creation> creations = code.creations(type).stream()
            .filter(creation -> distribution(creation.factory()) != null).toList();
        if (creations.isEmpty()) {
            return channels;
        }
        return channels.stream().map(channel -> destination(type, code, creations.stream()
            .filter(creation -> creation.method().equals(channel.method())).toList())
            .map(channel::withDestination).orElse(channel)).toList();
    }

    /**
     * Distribution of a destination by the way it is created.
     */
    private static Distribution distribution(final String factory) {
        return switch (factory) {
            case "createQueue", "ActiveMQQueue" -> Distribution.POINT_TO_POINT;
            case "createTopic", "ActiveMQTopic" -> Distribution.PUBLISH_SUBSCRIBE;
            default -> null;
        };
    }

    private static Optional<Destination> destination(final JavaType type, final JavaCode code,
            final List<Creation> creations) {
        if (creations.isEmpty()) {
            return Optional.empty();
        }
        final Set<Distribution> fixed = creations.stream().filter(creation -> creation.condition() == null)
            .map(creation -> distribution(creation.factory())).collect(java.util.stream.Collectors.toSet());
        final List<Creation> conditional = creations.stream().filter(creation -> creation.condition() != null)
            .toList();
        if (conditional.isEmpty()) {
            return Optional.of(Destination.of(null, fixed.size() == 1 ? fixed.iterator().next() : null));
        }
        final Creation.Condition condition = conditional.getFirst().condition();
        final Optional<Distribution> whenEqual = branch(conditional, condition, true);
        final Optional<Distribution> otherwise = branch(conditional, condition, false);
        final Optional<ConfigurationValue> setting = type.instanceFields().stream()
            .filter(field -> field.name().equals(condition.field())).findFirst()
            .flatMap(code::configuredValue).flatMap(ConfigurationValue::placeholder);
        if (whenEqual.isEmpty() || otherwise.isEmpty() || setting.isEmpty()) {
            return Optional.of(Destination.of(null, null));
        }
        return Optional.of(new Destination(null, null, null, new Destination.Choice(setting.get(),
            condition.constant(), whenEqual.get(), otherwise.get())));
    }

    private static Optional<Distribution> branch(final List<Creation> creations, final Creation.Condition condition,
            final boolean equal) {
        final Set<Distribution> found = creations.stream().filter(creation -> creation.condition().field()
            .equals(condition.field()) && creation.condition().constant().equals(condition.constant())
            && creation.condition().equal() == equal).map(creation -> distribution(creation.factory()))
            .collect(java.util.stream.Collectors.toSet());
        return found.size() == 1 ? Optional.of(found.iterator().next()) : Optional.empty();
    }

    @Override
    public Set<String> recognisedTypes() {
        final Set<String> names = new LinkedHashSet<>(List.of(LISTENER, "org.springframework.jms.core.JmsTemplate",
            "org.springframework.jms.core.JmsOperations", "jakarta.jms.JMSProducer", "javax.jms.JMSProducer",
            "jakarta.jms.MessageProducer", "javax.jms.MessageProducer"));
        names.addAll(MESSAGE_DRIVEN);
        return names;
    }

    /**
     * Destination of a message driven bean: from its activation configuration or its {@code mappedName}.
     */
    private static Optional<String> destination(final JavaAnnotation bean) {
        final List<JavaAnnotation> properties = bean.nestedList("activationConfig");
        for (final String wanted : ACTIVATION_DESTINATIONS) {
            for (final JavaAnnotation property : properties) {
                if (property.text("propertyName").filter(wanted::equals).isPresent()) {
                    final Optional<String> name = property.text("propertyValue");
                    if (name.isPresent()) {
                        return name;
                    }
                }
            }
        }
        return bean.text("mappedName");
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("org.springframework:spring-jms", LibraryGroup.MESSAGING)
            .library("jakarta.jms", LibraryGroup.MESSAGING).library("javax.jms", LibraryGroup.MESSAGING)
            .library("org.apache.activemq", LibraryGroup.MESSAGING);
    }
}
