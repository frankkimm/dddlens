package org.springframework.kafka.core;

/**
 * Stand-in for the template of Spring Kafka in the tests.
 *
 * @param <K> key
 * @param <V> value
 */
public class KafkaTemplate<K, V> {

    /**
     * Sends a message.
     *
     * @param topic the topic
     * @param value the value
     * @return nothing
     */
    public Object send(final String topic, final V value) {
        return null;
    }
}
