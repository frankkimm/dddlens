package de.kimmlingen.dddlens.adapter.out.java.kafka;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.adapter.out.java.api.Listeners;
import de.kimmlingen.dddlens.adapter.out.java.api.Senders;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Apache Kafka, also through Spring Kafka: listeners, templates and producers.
 */
public class KafkaTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-kafka";

    private static final Technology KAFKA = Technology.ofLabel("kafka");

    private static final String LISTENER = "org.springframework.kafka.annotation.KafkaListener";

    private static final Listeners LISTENERS = Listeners.annotation(LISTENER, "topics")
        .handlers("org.springframework.kafka.annotation.KafkaHandler");

    /** Characters that make a topic pattern match more than one topic; a dot is taken for itself. */
    private static final Pattern WILDCARDS = Pattern.compile("[*+?\\[\\](){}|^$\\\\]");

    /** A topic named by a field of the listener bean in the expression language of Spring. */
    private static final Pattern OWN_FIELD = Pattern.compile("#\\{\\s*__listener\\.(\\w+)\\s*}");

    private static final Senders SENDERS = Senders.calls("org/springframework/kafka/core/KafkaTemplate", "send")
        .and("org/springframework/kafka/core/KafkaOperations", "send")
        .and("org/apache/kafka/clients/producer/", "send")
        .injected(List.of("jakarta.annotation.Resource", "javax.annotation.Resource"),
            List.of("lookup", "mappedName", "name"));

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public KafkaTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    /**
     * {@inheritDoc}. A listener without topics is named by a topic pattern without wildcards; a topic given as
     * {@code #{__listener.field}} is the constant value of that field of the listener itself.
     */
    @Override
    public List<MessageChannel> received(final JavaType type, final JavaCode code) {
        final List<MessageChannel> result = new ArrayList<>();
        for (final MessageChannel channel : LISTENERS.read(type, KAFKA)) {
            if (!channel.named()) {
                result.add(pattern(type, channel.method()).map(name -> MessageChannel.of(name, KAFKA, Flow.IN,
                    channel.type(), channel.method())).orElse(channel));
                continue;
            }
            final Matcher bean = OWN_FIELD.matcher(channel.name());
            result.add(bean.matches() ? code.constant(type.name() + "." + bean.group(1))
                .map(name -> MessageChannel.of(name, KAFKA, Flow.IN, channel.type(), channel.method()))
                .orElse(channel) : channel);
        }
        return result;
    }

    /** The topic pattern of the listener method, if it names a single topic. */
    private static Optional<String> pattern(final JavaType type, final String method) {
        return type.methods().stream().filter(candidate -> candidate.name().equals(method))
            .flatMap(candidate -> candidate.annotation(LISTENER).stream())
            .flatMap(listener -> listener.text("topicPattern").stream()).map(String::strip)
            .filter(text -> !text.isEmpty() && !WILDCARDS.matcher(text).find()).findFirst();
    }

    @Override
    public List<MessageChannel> sent(final JavaType type, final JavaCode code) {
        return SENDERS.read(type, code, KAFKA);
    }

    @Override
    public Set<String> recognisedTypes() {
        return Set.of(LISTENER, "org.springframework.kafka.core.KafkaTemplate",
            "org.springframework.kafka.core.KafkaOperations");
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("org.springframework.kafka", LibraryGroup.MESSAGING)
            .library("org.apache.kafka", LibraryGroup.MESSAGING);
    }
}
