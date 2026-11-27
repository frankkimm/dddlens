package de.kimmlingen.dddlens.domain.diagram;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Sequence of calls, independent of any output format: participants in the order of their first appearance and the
 * steps between them. A directly repeated equal call without nested calls is kept once, an execution without nested
 * calls gets no activation.
 */
public final class Sequence {

    /**
     * Participant of the sequence.
     *
     * @param alias      short key used by the steps, e.g. {@code P1}
     * @param name       displayed name
     * @param stereotype stereotype without angle brackets
     * @param key        unique key of the participant, usually the binary class name; {@code null} if unknown
     */
    public record Participant(String alias, String name, String stereotype, String key) {

        /**
         * Validates the components.
         *
         * @param alias      alias
         * @param name       name
         * @param stereotype stereotype
         * @param key        key
         */
        public Participant {
            Objects.requireNonNull(alias, "alias");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(stereotype, "stereotype");
        }

        /**
         * Creates a participant without key.
         *
         * @param alias      alias
         * @param name       name
         * @param stereotype stereotype
         */
        public Participant(final String alias, final String name, final String stereotype) {
            this(alias, name, stereotype, null);
        }

        /**
         * Returns the type of the participant if it is a class.
         *
         * @return the type named by the key, empty without key
         */
        public java.util.Optional<TypeRef> type() {
            return key == null || key.isBlank() ? java.util.Optional.empty() : java.util.Optional.of(TypeRef.of(key));
        }
    }

    /**
     * Kind of a step.
     */
    public enum StepKind {
        /** Incoming call that starts the sequence. */
        START,
        /** Call from one participant to another. */
        CALL,
        /** Start of an execution. */
        ACTIVATE,
        /** End of an execution. */
        DEACTIVATE,
        /** Note at a participant. */
        NOTE
    }

    /**
     * Step of the sequence.
     *
     * @param kind kind
     * @param from alias of the caller; {@code null} for start, activation and note
     * @param to   alias of the callee, the activated participant or the participant of the note
     * @param text label of the call or text of the note; {@code null} for activations
     */
    public record Step(StepKind kind, String from, String to, String text) {

        /**
         * Validates the components.
         *
         * @param kind kind
         * @param from caller
         * @param to   callee
         * @param text text
         */
        public Step {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(to, "to");
        }
    }

    private final Map<String, Participant> participants = new LinkedHashMap<>();

    private final List<Step> steps = new ArrayList<>();

    private Step lastCall;

    /**
     * Creates a participant unless it exists.
     *
     * @param id         unique key, usually the binary class name
     * @param name       displayed name
     * @param stereotype stereotype without angle brackets
     * @return alias of the participant
     */
    public String participant(final String id, final String name, final String stereotype) {
        final Participant known = participants.get(id);
        if (known != null) {
            return known.alias();
        }
        final Participant participant = new Participant("P" + (participants.size() + 1), name, stereotype, id);
        participants.put(id, participant);
        return participant.alias();
    }

    /**
     * Adds the incoming call that starts the sequence and activates the participant.
     *
     * @param to    alias of the called participant
     * @param label label
     */
    public void start(final String to, final String label) {
        steps.add(new Step(StepKind.START, null, to, oneLine(label)));
        steps.add(new Step(StepKind.ACTIVATE, null, to, null));
    }

    /**
     * Adds a call. A directly repeated equal call without nested calls is shown once.
     *
     * @param from  alias of the caller
     * @param to    alias of the callee
     * @param label label, usually the method with parameter types
     * @return {@code true} if the call was added
     */
    public boolean call(final String from, final String to, final String label) {
        final Step step = new Step(StepKind.CALL, from, to, oneLine(label));
        if (step.equals(lastCall) && !steps.isEmpty() && steps.get(steps.size() - 1).equals(step)) {
            return false;
        }
        steps.add(step);
        lastCall = step;
        return true;
    }

    /**
     * Starts an execution of a participant.
     *
     * @param alias alias of the participant
     */
    public void activate(final String alias) {
        steps.add(new Step(StepKind.ACTIVATE, null, alias, null));
    }

    /**
     * Ends the execution of a participant; an execution without nested calls is removed.
     *
     * @param alias alias of the participant
     */
    public void deactivate(final String alias) {
        final Step last = steps.get(steps.size() - 1);
        if (last.kind() == StepKind.ACTIVATE && last.to().equals(alias)) {
            steps.remove(steps.size() - 1);
        } else {
            steps.add(new Step(StepKind.DEACTIVATE, null, alias, null));
        }
        lastCall = null;
    }

    /**
     * Adds a note at a participant.
     *
     * @param alias alias of the participant
     * @param text  text of the note
     */
    public void note(final String alias, final String text) {
        steps.add(new Step(StepKind.NOTE, null, alias, oneLine(text)));
        lastCall = null;
    }

    /**
     * Returns the participants.
     *
     * @return participants in order of their first appearance
     */
    public List<Participant> participants() {
        return List.copyOf(participants.values());
    }

    /**
     * Returns the steps.
     *
     * @return steps in order
     */
    public List<Step> steps() {
        return List.copyOf(steps);
    }

    private static String oneLine(final String text) {
        return text.replace("\n", " ");
    }
}
