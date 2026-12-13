package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Section {@code processes} of {@code dddlens.yaml}: whether process models are read, patterns of the project that
 * name work types and deployed models without code of a known library, and messages mapped onto channels.
 *
 * @param enabled     {@code false} reads no process models
 * @param workers     patterns of performers
 * @param deployments patterns of deployed models
 * @param messages    messages mapped onto channels or contract channels
 */
public record ProcessesConfig(boolean enabled, List<WorkerPattern> workers, List<DeploymentPattern> deployments,
        List<MessageMapping> messages) {

    /** The default: models are read, no patterns. */
    public static final ProcessesConfig DEFAULTS = new ProcessesConfig(true, null, null, null);

    /**
     * Copies the lists.
     *
     * @param enabled     whether models are read
     * @param workers     patterns of performers; {@code null} becomes empty
     * @param deployments patterns of deployments; {@code null} becomes empty
     * @param messages    mapped messages; {@code null} becomes empty
     */
    public ProcessesConfig {
        workers = workers == null ? List.of() : List.copyOf(workers);
        deployments = deployments == null ? List.of() : List.copyOf(deployments);
        messages = messages == null ? List.of() : List.copyOf(messages);
    }

    /**
     * Checks the patterns.
     *
     * @return the violations as text; empty if all hold
     */
    public List<String> violations() {
        final List<String> result = new ArrayList<>();
        for (int i = 0; i < workers.size(); i++) {
            result.addAll(workers.get(i).violations("processes.workers[" + i + "]"));
        }
        for (int i = 0; i < deployments.size(); i++) {
            if (deployments.get(i).configuration().isBlank()) {
                result.add("processes.deployments[" + i + "] needs configuration.");
            }
        }
        for (int i = 0; i < messages.size(); i++) {
            final MessageMapping mapping = messages.get(i);
            if (mapping.message().isBlank() || mapping.channel().isBlank() == mapping.contract().isBlank()) {
                result.add("processes.messages[" + i + "] needs message and either channel or contract.");
            }
        }
        return result;
    }

    /**
     * A pattern of performers: implementations of a type whose key names a configuration key of the work type, or
     * the values of configuration keys registered by one class.
     *
     * @param implementing type whose implementations perform; empty for a pattern of configuration only
     * @param key          method without parameters whose value is the key; with {@code implementing}
     * @param workType     configuration key of the work type, with {@code {key}} or {@code *}
     * @param method       performing method; empty picks it
     * @param registeredBy class that registers the performers of a pattern of configuration only
     * @param kind         kind of the performers
     */
    public record WorkerPattern(String implementing, String key, String workType, String method, String registeredBy,
            Kind kind) {

        /**
         * Kind of the performers of a pattern.
         */
        public enum Kind {
            /** Performs steps. */
            STEP,
            /** Accompanies a step, e.g. on its creation. */
            COMPANION,
            /** Jumps to an element of a process. */
            JUMP;

            /**
             * Reads a kind.
             *
             * @param text {@code step}, {@code companion} or {@code jump}; {@code null} means step
             * @return the kind
             * @throws IllegalArgumentException for another text
             */
            public static Kind parse(final String text) {
                return text == null || text.isBlank() ? STEP : valueOf(text.strip().toUpperCase(Locale.ROOT));
            }
        }

        /**
         * Normalises empty values.
         *
         * @param implementing type; {@code null} becomes empty
         * @param key          key method; {@code null} becomes empty
         * @param workType     configuration key; {@code null} becomes empty
         * @param method       method; {@code null} becomes empty
         * @param registeredBy registering class; {@code null} becomes empty
         * @param kind         kind; {@code null} becomes {@link Kind#STEP}
         */
        public WorkerPattern {
            implementing = implementing == null ? "" : implementing.strip();
            key = key == null ? "" : key.strip();
            workType = workType == null ? "" : workType.strip();
            method = method == null ? "" : method.strip();
            registeredBy = registeredBy == null ? "" : registeredBy.strip();
            kind = kind == null ? Kind.STEP : kind;
        }

        /**
         * Checks the pattern.
         *
         * @param at where the pattern stands, for the text
         * @return the violations
         */
        public List<String> violations(final String at) {
            final List<String> result = new ArrayList<>();
            if (workType.isEmpty()) {
                result.add(at + " needs workType.");
            }
            if (!implementing.isEmpty()) {
                if (key.isEmpty()) {
                    result.add(at + " needs key with implementing.");
                }
                if (workType.indexOf("{key}") < 0 || workType.indexOf("{key}") != workType.lastIndexOf("{key}")) {
                    result.add(at + " needs {key} exactly once in workType.");
                }
            } else if (registeredBy.isEmpty()) {
                result.add(at + " needs registeredBy without implementing.");
            }
            return result;
        }

        /**
         * Short text of the pattern, for hints.
         *
         * @return e.g. the work type key
         */
        public String label() {
            return implementing.isEmpty() ? workType : implementing + " → " + workType;
        }
    }

    /**
     * A pattern of deployed models: configuration keys whose values name resources or process identifiers.
     *
     * @param configuration configuration key with {@code *}
     * @param processId     {@code true} if the values are process identifiers, {@code false} for resources
     */
    public record DeploymentPattern(String configuration, boolean processId) {

        /**
         * Normalises the key.
         *
         * @param configuration key; {@code null} becomes empty
         * @param processId     kind of the values
         */
        public DeploymentPattern {
            configuration = configuration == null ? "" : configuration.strip();
        }
    }

    /**
     * A message mapped onto a channel or a channel of a contract.
     *
     * @param message  name of the message
     * @param channel  channel; empty if a contract channel is named
     * @param contract channel of a contract; empty if a channel is named
     */
    public record MessageMapping(String message, String channel, String contract) {

        /**
         * Normalises empty values.
         *
         * @param message  name; {@code null} becomes empty
         * @param channel  channel; {@code null} becomes empty
         * @param contract contract channel; {@code null} becomes empty
         */
        public MessageMapping {
            message = message == null ? "" : message.strip();
            channel = channel == null ? "" : channel.strip();
            contract = contract == null ? "" : contract.strip();
        }
    }
}
