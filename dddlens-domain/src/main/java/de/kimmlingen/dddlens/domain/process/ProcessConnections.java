package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What connects a process with the code beyond its steps: its messages with the code sending them and the channel
 * they go through, its errors with the code throwing them, and its variables with who reads and writes them. All of
 * the leading version.
 *
 * @param messages  the messages, in the order of the elements naming them
 * @param errors    the errors, in the order of the elements naming them
 * @param variables the variables, sorted by name
 */
public record ProcessConnections(List<MessageUse> messages, List<ErrorUse> errors, List<VariableUse> variables) {

    /**
     * Copies the lists.
     *
     * @param messages  {@code null} becomes empty
     * @param errors    {@code null} becomes empty
     * @param variables {@code null} becomes empty
     */
    public ProcessConnections {
        messages = messages == null ? List.of() : List.copyOf(messages);
        errors = errors == null ? List.of() : List.copyOf(errors);
        variables = variables == null ? List.of() : List.copyOf(variables);
    }

    /**
     * A message of a process.
     *
     * @param name     its name, else its identifier
     * @param elements identifiers of the elements naming it
     * @param waits    {@code true} if an element waits for it
     * @param external {@code true} if a message flow brings it from outside the model
     * @param senders  the code sending or correlating it, as {@code Type#method}
     * @param link     the channel it goes through; {@code null} if unknown
     */
    public record MessageUse(String name, List<String> elements, boolean waits, boolean external,
            List<String> senders, MessageLink link) {

        /**
         * Copies the lists.
         *
         * @param name     not {@code null}
         * @param elements {@code null} becomes empty
         * @param waits    whether an element waits for it
         * @param external whether it comes from outside
         * @param senders  {@code null} becomes empty
         * @param link     channel or {@code null}
         */
        public MessageUse {
            elements = elements == null ? List.of() : List.copyOf(elements);
            senders = senders == null ? List.of() : List.copyOf(senders);
        }
    }

    /**
     * An error of a process.
     *
     * @param code     its code, else its identifier
     * @param elements identifiers of the elements naming it
     * @param throwers the code throwing it, as {@code Type#method}
     */
    public record ErrorUse(String code, List<String> elements, List<String> throwers) {

        /**
         * Copies the lists.
         *
         * @param code     not {@code null}
         * @param elements {@code null} becomes empty
         * @param throwers {@code null} becomes empty
         */
        public ErrorUse {
            elements = elements == null ? List.of() : List.copyOf(elements);
            throwers = throwers == null ? List.of() : List.copyOf(throwers);
        }
    }

    /**
     * A variable of a process.
     *
     * @param name    its name
     * @param readers identifiers of the elements reading it
     * @param writers identifiers of the elements writing it, and the code writing it as {@code Type#method}
     */
    public record VariableUse(String name, List<String> readers, List<String> writers) {

        /**
         * Copies the lists.
         *
         * @param name    not {@code null}
         * @param readers {@code null} becomes empty
         * @param writers {@code null} becomes empty
         */
        public VariableUse {
            readers = readers == null ? List.of() : List.copyOf(readers);
            writers = writers == null ? List.of() : List.copyOf(writers);
        }
    }

    /**
     * Collects the connections of a process.
     *
     * @param facts the processes of the application with its code
     * @param entry the process
     * @return the connections
     */
    public static ProcessConnections of(final ProcessFacts facts, final ProcessEntry entry) {
        final ProcessModel model = entry.leading().model();
        final Map<String, List<String>> messageElements = new LinkedHashMap<>();
        final Set<String> waiting = new LinkedHashSet<>();
        final Set<String> external = new LinkedHashSet<>();
        final Map<String, List<String>> errorElements = new LinkedHashMap<>();
        final Map<String, Set<String>> readers = new TreeMap<>();
        final Map<String, Set<String>> writers = new TreeMap<>();
        for (final ProcessElement element : entry.process().elements()) {
            if (element.message() != null) {
                final String name = model.message(element.message()).map(message -> message.name() == null
                    ? message.id() : message.name()).orElse(element.message());
                messageElements.computeIfAbsent(name, key -> new ArrayList<>()).add(element.id());
                if (ProcessBinding.waits(element)) {
                    waiting.add(name);
                }
                if (ProcessBinding.fromOutside(model, element)) {
                    external.add(name);
                }
            }
            if (element.error() != null) {
                errorElements.computeIfAbsent(model.error(element.error()).map(error -> error.code() == null
                    ? error.id() : error.code()).orElse(element.error()), key -> new ArrayList<>()).add(element.id());
            }
            element.reads().forEach(name -> readers.computeIfAbsent(name, key -> new LinkedHashSet<>())
                .add(element.id()));
            element.writes().forEach(name -> writers.computeIfAbsent(name, key -> new LinkedHashSet<>())
                .add(element.id()));
        }
        final List<MessageUse> messages = new ArrayList<>();
        messageElements.forEach((name, elements) -> messages.add(new MessageUse(name, elements,
            waiting.contains(name), external.contains(name), code(facts, name, ProcessCodeUse.Kind.PUBLISHES_MESSAGE,
                ProcessCodeUse.Kind.CORRELATES_MESSAGE), facts.message(entry.key(), name).orElse(null))));
        final List<ErrorUse> errors = new ArrayList<>();
        errorElements.forEach((code, elements) -> errors.add(new ErrorUse(code, elements, code(facts, code,
            ProcessCodeUse.Kind.THROWS_ERROR))));
        for (final ProcessCodeUse use : facts.code().uses(ProcessCodeUse.Kind.WRITES_VARIABLE)) {
            if (readers.containsKey(use.value()) || writers.containsKey(use.value())) {
                writers.computeIfAbsent(use.value(), key -> new LinkedHashSet<>()).add(name(use));
            }
        }
        final Set<String> names = new java.util.TreeSet<>(readers.keySet());
        names.addAll(writers.keySet());
        final List<VariableUse> variables = names.stream().map(name -> new VariableUse(name,
            List.copyOf(readers.getOrDefault(name, Set.of())), List.copyOf(writers.getOrDefault(name, Set.of()))))
            .toList();
        return new ProcessConnections(messages, errors, variables);
    }

    private static List<String> code(final ProcessFacts facts, final String value,
            final ProcessCodeUse.Kind... kinds) {
        final Set<String> result = new LinkedHashSet<>();
        for (final ProcessCodeUse.Kind kind : kinds) {
            facts.code().uses(kind).stream().filter(use -> value.equals(use.value()))
                .forEach(use -> result.add(name(use)));
        }
        return List.copyOf(result);
    }

    private static String name(final ProcessCodeUse use) {
        return use.type().qualifiedName() + (use.method() == null || use.method().isBlank() ? ""
            : "#" + use.method());
    }
}
