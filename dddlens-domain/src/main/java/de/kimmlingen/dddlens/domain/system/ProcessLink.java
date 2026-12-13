package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.StepCall;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A process on the process map of the system: the application whose models hold it, the applications that perform
 * its steps and those their code calls further, the processes it starts by call activities and the processes its
 * messages reach.
 *
 * @param application the application whose process models hold it
 * @param process     key of the process in that application
 * @param name        name for people
 * @param deployed    whether the code of the application deploys the leading version
 * @param performers  applications whose code performs its steps, sorted
 * @param reached     applications the code of the performers calls, sorted
 * @param calls       processes its call activities start
 * @param messages    processes waiting for messages it or its performers send
 * @param deliveries  the environments and deliveries its application is delivered with, sorted by environment
 * @param stepCalls   the other participants each step reaches over interfaces or channels, sorted
 */
public record ProcessLink(String application, String process, String name, boolean deployed, List<String> performers,
        List<String> reached, List<Call> calls, List<Message> messages, List<ProcessDelivery> deliveries,
        List<StepCall> stepCalls) implements Comparable<ProcessLink> {

    /**
     * Validates the components and copies the lists.
     *
     * @param application not blank
     * @param process     not blank
     * @param name        {@code null} becomes the key
     * @param deployed    whether deployed
     * @param performers  {@code null} becomes empty
     * @param reached     {@code null} becomes empty
     * @param calls       {@code null} becomes empty
     * @param messages    {@code null} becomes empty
     * @param deliveries  {@code null} becomes empty
     * @param stepCalls   {@code null} becomes empty
     */
    public ProcessLink {
        if (application == null || application.isBlank() || process == null || process.isBlank()) {
            throw new IllegalArgumentException("a process of the map needs application and key");
        }
        name = name == null || name.isBlank() ? process : name;
        performers = performers == null ? List.of() : performers.stream().distinct().sorted().toList();
        reached = reached == null ? List.of() : reached.stream().distinct().sorted().toList();
        calls = calls == null ? List.of() : List.copyOf(calls);
        messages = messages == null ? List.of() : List.copyOf(messages);
        deliveries = deliveries == null ? List.of() : List.copyOf(deliveries);
        stepCalls = stepCalls == null ? List.of() : stepCalls.stream().distinct().sorted().toList();
    }

    /**
     * Creates a process of the map without deliveries and without the calls of its steps.
     *
     * @param application not blank
     * @param process     not blank
     * @param name        {@code null} becomes the key
     * @param deployed    whether deployed
     * @param performers  {@code null} becomes empty
     * @param reached     {@code null} becomes empty
     * @param calls       {@code null} becomes empty
     * @param messages    {@code null} becomes empty
     */
    public ProcessLink(final String application, final String process, final String name, final boolean deployed,
            final List<String> performers, final List<String> reached, final List<Call> calls,
            final List<Message> messages) {
        this(application, process, name, deployed, performers, reached, calls, messages, null, null);
    }

    /**
     * Returns this process with the deliveries of its application.
     *
     * @param delivered the deliveries
     * @return the process
     */
    public ProcessLink withDeliveries(final List<ProcessDelivery> delivered) {
        return new ProcessLink(application, process, name, deployed, performers, reached, calls, messages,
            delivered, stepCalls);
    }

    /**
     * Returns the applications taking part: its own, the performers, the applications they call and those holding
     * the processes it starts or sends messages to.
     *
     * @return the names, its own first, each once
     */
    public List<String> applications() {
        final Set<String> all = new LinkedHashSet<>(List.of(application));
        all.addAll(performers);
        all.addAll(reached);
        calls.stream().filter(call -> call.application() != null).forEach(call -> all.add(call.application()));
        messages.forEach(message -> all.add(message.application()));
        return new ArrayList<>(all);
    }

    /**
     * Orders by application, then by key.
     *
     * @param other the other process
     * @return the order
     */
    @Override
    public int compareTo(final ProcessLink other) {
        final int byApplication = application.compareTo(other.application);
        return byApplication != 0 ? byApplication : process.compareTo(other.process);
    }

    /**
     * A process a call activity starts.
     *
     * @param element     identifier of the call activity
     * @param process     identifier of the process it starts, as the model names it
     * @param application the application whose models hold that process, or {@code null} if none does
     * @param key         key of that process in that application, or {@code null} if none does
     */
    public record Call(String element, String process, String application, String key) {

        /**
         * Validates the components.
         *
         * @param element     not blank
         * @param process     not blank
         * @param application application or {@code null}
         * @param key         key or {@code null}
         */
        public Call {
            if (element == null || element.isBlank() || process == null || process.isBlank()) {
                throw new IllegalArgumentException("a call needs element and process");
            }
        }

        /**
         * Tells whether the started process is among the models of the workspace.
         *
         * @return {@code true} if an application holds it
         */
        public boolean known() {
            return application != null;
        }
    }

    /**
     * A message that reaches a process waiting for it.
     *
     * @param message     name of the message
     * @param application the application whose models hold the waiting process
     * @param process     key of the waiting process
     * @param basis       whether the model throws it or code of a performer sends it
     */
    public record Message(String message, String application, String process, Basis basis) {

        /**
         * Validates the components.
         *
         * @param message     not blank
         * @param application not blank
         * @param process     not blank
         * @param basis       required
         */
        public Message {
            if (message == null || message.isBlank() || application == null || application.isBlank()
                || process == null || process.isBlank() || basis == null) {
                throw new IllegalArgumentException("a message needs name, target and basis");
            }
        }
    }

    /**
     * Where a message between processes comes from.
     */
    public enum Basis {
        /** An event or task of the model throws it. */
        MODEL,
        /** Code performing a step publishes it. */
        CODE;

        /**
         * Name for exports.
         *
         * @return the name in lower case
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
