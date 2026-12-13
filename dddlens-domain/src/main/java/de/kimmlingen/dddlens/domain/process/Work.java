package de.kimmlingen.dddlens.domain.process;

import java.util.List;

/**
 * The work a step hands to code, as its model describes it: the work type a performer subscribes to, the companions
 * that run around the step and who is responsible for a step of a person.
 *
 * @param workType   work type, a text or an expression of the engine; {@code null} if the step names none
 * @param dynamic    {@code true} if the work type is an expression and known only at run time
 * @param retries    number of retries as written, or {@code null}
 * @param companions further work types of the step, e.g. before it starts or after it ends
 * @param assignment who is responsible for a step of a person, or {@code null}
 */
public record Work(String workType, boolean dynamic, String retries, List<Companion> companions,
        Assignment assignment) {

    /** Work without any information. */
    public static final Work NONE = new Work(null, false, null, List.of(), null);

    /**
     * Normalises the texts.
     *
     * @param workType   work type; blank becomes {@code null}, it is stripped
     * @param dynamic    expression or not
     * @param retries    retries; blank becomes {@code null}
     * @param companions companions; {@code null} becomes empty
     * @param assignment assignment; one without any text becomes {@code null}
     */
    public Work {
        workType = blankToNull(workType);
        retries = blankToNull(retries);
        companions = companions == null ? List.of() : List.copyOf(companions);
        assignment = assignment == null || assignment.empty() ? null : assignment;
    }

    /**
     * Tells whether the step names any work type of its own or of a companion.
     *
     * @return {@code true} if there is a work type
     */
    public boolean named() {
        return workType != null || !companions.isEmpty();
    }

    /**
     * A name as one line: modellers break long names into lines; blanks, tabs and line breaks become one blank.
     *
     * @param text the name; may be {@code null}
     * @return the name on one line, {@code null} if blank
     */
    static String label(final String text) {
        return text == null || text.isBlank() ? null : text.strip().replaceAll("\\s+", " ");
    }

    static String blankToNull(final String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    /**
     * Work that runs around a step, e.g. when a task of a person is created or completed.
     *
     * @param eventType when it runs, e.g. {@code creating} or {@code completing}
     * @param workType  its work type, a text or an expression
     */
    public record Companion(String eventType, String workType) {

        /**
         * Validates the work type.
         *
         * @param eventType when it runs; blank becomes {@code null}
         * @param workType  work type; not blank, it is stripped
         */
        public Companion {
            eventType = blankToNull(eventType);
            if (workType == null || workType.isBlank()) {
                throw new IllegalArgumentException("a companion needs a work type");
            }
            workType = workType.strip();
        }

        /**
         * Tells whether the work type is an expression known only at run time.
         *
         * @return {@code true} for an expression
         */
        public boolean dynamic() {
            return workType.startsWith("=");
        }
    }

    /**
     * Who is responsible for a step of a person, as written in the model; expressions are not evaluated.
     *
     * @param assignee        person, or {@code null}
     * @param candidateGroups groups, or {@code null}
     * @param candidateUsers  persons, or {@code null}
     */
    public record Assignment(String assignee, String candidateGroups, String candidateUsers) {

        /**
         * Normalises the texts.
         *
         * @param assignee        person; blank becomes {@code null}
         * @param candidateGroups groups; blank becomes {@code null}
         * @param candidateUsers  persons; blank becomes {@code null}
         */
        public Assignment {
            assignee = blankToNull(assignee);
            candidateGroups = blankToNull(candidateGroups);
            candidateUsers = blankToNull(candidateUsers);
        }

        /**
         * Tells whether nothing is written.
         *
         * @return {@code true} without any text
         */
        public boolean empty() {
            return assignee == null && candidateGroups == null && candidateUsers == null;
        }
    }
}
