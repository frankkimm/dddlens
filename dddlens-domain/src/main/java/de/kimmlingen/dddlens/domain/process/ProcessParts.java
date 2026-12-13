package de.kimmlingen.dddlens.domain.process;

import java.util.List;
import java.util.TreeSet;

/**
 * The smaller parts of a process model besides its elements: flows, participants, message flows, messages and
 * errors.
 */
public final class ProcessParts {

    private ProcessParts() {
    }

    /**
     * A flow from one element of a process to the next.
     *
     * @param id            identifier
     * @param source        identifier of the element it leaves
     * @param target        identifier of the element it enters
     * @param name          name for people, or {@code null}
     * @param condition     its condition as written, not evaluated, or {@code null}
     * @param readVariables names of the variables the condition reads, sorted
     */
    public record ProcessFlow(String id, String source, String target, String name, String condition,
            java.util.Set<String> readVariables) {

        /**
         * Validates the components.
         *
         * @param id            identifier; not blank
         * @param source        source; not blank
         * @param target        target; not blank
         * @param name          name; blank becomes {@code null}
         * @param condition     condition; blank becomes {@code null}
         * @param readVariables read variables; {@code null} becomes empty
         */
        public ProcessFlow {
            if (id == null || id.isBlank() || source == null || source.isBlank() || target == null
                || target.isBlank()) {
                throw new IllegalArgumentException("a flow needs identifier, source and target: " + id);
            }
            name = Work.label(name);
            condition = Work.blankToNull(condition);
            readVariables = java.util.Collections.unmodifiableSortedSet(new TreeSet<>(readVariables == null
                ? List.of() : readVariables));
        }
    }

    /**
     * A participant of a collaboration, drawn as a pool.
     *
     * @param id         identifier
     * @param name       name for people, or {@code null}
     * @param processRef identifier of the process it runs, or {@code null} for a participant outside the model
     */
    public record Participant(String id, String name, String processRef) {

        /**
         * Validates the components.
         *
         * @param id         identifier; not blank
         * @param name       name; blank becomes {@code null}
         * @param processRef process; blank becomes {@code null}
         */
        public Participant {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("a participant needs an identifier");
            }
            name = Work.label(name);
            processRef = Work.blankToNull(processRef);
        }

        /**
         * Tells whether the participant runs no process of the model, e.g. a customer or another system.
         *
         * @return {@code true} without process
         */
        public boolean external() {
            return processRef == null;
        }

        /**
         * Returns the name for people: the name or, without one, the identifier.
         *
         * @return the label
         */
        public String label() {
            return name == null ? id : name;
        }
    }

    /**
     * A message flow between participants.
     *
     * @param id      identifier
     * @param source  identifier of the element or participant it leaves
     * @param target  identifier of the element or participant it enters
     * @param name    name for people, or {@code null}
     * @param message identifier of the message, or {@code null}
     */
    public record MessageFlow(String id, String source, String target, String name, String message) {

        /**
         * Validates the components.
         *
         * @param id      identifier; not blank
         * @param source  source; not blank
         * @param target  target; not blank
         * @param name    name; blank becomes {@code null}
         * @param message message; blank becomes {@code null}
         */
        public MessageFlow {
            if (id == null || id.isBlank() || source == null || source.isBlank() || target == null
                || target.isBlank()) {
                throw new IllegalArgumentException("a message flow needs identifier, source and target: " + id);
            }
            name = Work.label(name);
            message = Work.blankToNull(message);
        }
    }

    /**
     * A message the model declares.
     *
     * @param id          identifier
     * @param name        name the engine correlates by, or {@code null}
     * @param correlation expression of the correlation key as written, or {@code null}
     */
    public record ProcessMessage(String id, String name, String correlation) {

        /**
         * Validates the components.
         *
         * @param id          identifier; not blank
         * @param name        name; blank becomes {@code null}
         * @param correlation correlation; blank becomes {@code null}
         */
        public ProcessMessage {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("a message needs an identifier");
            }
            name = Work.label(name);
            correlation = Work.blankToNull(correlation);
        }

        /**
         * Tells whether the name is missing or a placeholder a modeler leaves, e.g. {@code Message_0x1}: lower case
         * letters and digits with at least one digit. {@code Message_PaymentReceived} is a name.
         *
         * @return {@code true} for a missing or placeholder name
         */
        public boolean placeholder() {
            return name == null || name.matches("Message_(?=[0-9a-z]*[0-9])[0-9a-z]+");
        }

        /**
         * Returns the name for people: the name or, without one, the identifier.
         *
         * @return the label
         */
        public String label() {
            return name == null ? id : name;
        }
    }

    /**
     * An error the model declares.
     *
     * @param id   identifier
     * @param name name for people, or {@code null}
     * @param code code the code throws, or {@code null}
     */
    public record ProcessError(String id, String name, String code) {

        /**
         * Validates the components.
         *
         * @param id   identifier; not blank
         * @param name name; blank becomes {@code null}
         * @param code code; blank becomes {@code null}
         */
        public ProcessError {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("an error needs an identifier");
            }
            name = Work.label(name);
            code = Work.blankToNull(code);
        }

        /**
         * Returns the name for people: the code, the name or the identifier.
         *
         * @return the label
         */
        public String label() {
            return code != null ? code : name != null ? name : id;
        }
    }
}
