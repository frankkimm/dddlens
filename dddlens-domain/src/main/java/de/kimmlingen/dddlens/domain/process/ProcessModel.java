package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.process.ProcessParts.MessageFlow;
import de.kimmlingen.dddlens.domain.process.ProcessParts.Participant;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessError;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessMessage;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * A file with process models: its processes, the participants and message flows of its collaboration, the messages
 * and errors it declares. Unique by origin and path.
 *
 * @param origin       where the file comes from: the application, or a source of further models of it
 * @param path         path of the file in its origin, with {@code /}, e.g. {@code processes/order.bpmn}
 * @param processes    processes in the order of the file
 * @param participants participants of the collaboration
 * @param messageFlows message flows of the collaboration
 * @param messages     declared messages
 * @param errors       declared errors
 * @param hasLayout    {@code true} if the file carries a drawing of its processes
 * @param notes        what the file leaves open, e.g. empty properties a modeler left; for hints
 * @param text         the text of the file, for drawing it
 * @param lines        line of each element, flow, participant, message and error by identifier, for links into the file
 * @param file         the file it was read from, absolute, for links into the sources; {@code null} if it was read
 *                     from an archive or is not known. Not part of the export.
 */
public record ProcessModel(Origin origin, String path, List<Process> processes, List<Participant> participants,
        List<MessageFlow> messageFlows, List<ProcessMessage> messages, List<ProcessError> errors, boolean hasLayout,
        List<String> notes, String text, Map<String, Integer> lines, Path file) {

    /**
     * Validates the components.
     *
     * @param origin       origin; not {@code null}
     * @param path         path; not blank, backslashes become {@code /}
     * @param processes    processes; {@code null} becomes empty
     * @param participants participants; {@code null} becomes empty
     * @param messageFlows message flows; {@code null} becomes empty
     * @param messages     messages; {@code null} becomes empty
     * @param errors       errors; {@code null} becomes empty
     * @param hasLayout    drawing or not
     * @param notes        notes; {@code null} becomes empty
     * @param text         text; {@code null} becomes empty
     * @param lines        lines; {@code null} becomes empty
     * @param file         file or {@code null}
     */
    public ProcessModel {
        lines = lines == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(lines));
        if (origin == null) {
            throw new IllegalArgumentException("a process model needs an origin");
        }
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("a process model needs a path");
        }
        path = path.strip().replace('\\', '/');
        processes = processes == null ? List.of() : List.copyOf(processes);
        participants = participants == null ? List.of() : List.copyOf(participants);
        messageFlows = messageFlows == null ? List.of() : List.copyOf(messageFlows);
        messages = messages == null ? List.of() : List.copyOf(messages);
        errors = errors == null ? List.of() : List.copyOf(errors);
        notes = notes == null ? List.of() : List.copyOf(notes);
        text = text == null ? "" : text;
    }

    /**
     * Creates a model without the file it was read from.
     *
     * @param origin       origin
     * @param path         path
     * @param processes    processes
     * @param participants participants
     * @param messageFlows message flows
     * @param messages     messages
     * @param errors       errors
     * @param hasLayout    drawing or not
     * @param notes        notes
     * @param text         text
     * @param lines        lines
     */
    public ProcessModel(final Origin origin, final String path, final List<Process> processes,
            final List<Participant> participants, final List<MessageFlow> messageFlows,
            final List<ProcessMessage> messages, final List<ProcessError> errors, final boolean hasLayout,
            final List<String> notes, final String text, final Map<String, Integer> lines) {
        this(origin, path, processes, participants, messageFlows, messages, errors, hasLayout, notes, text, lines,
            null);
    }

    /**
     * Returns this model with the file it was read from.
     *
     * @param source the file, absolute; {@code null} if not known
     * @return the model
     */
    public ProcessModel withFile(final Path source) {
        return new ProcessModel(origin, path, processes, participants, messageFlows, messages, errors, hasLayout,
            notes, text, lines, source);
    }

    /**
     * Creates a model without lines.
     *
     * @param origin       origin
     * @param path         path
     * @param processes    processes
     * @param participants participants
     * @param messageFlows message flows
     * @param messages     messages
     * @param errors       errors
     * @param hasLayout    drawing or not
     * @param notes        notes
     * @param text         text
     */
    public ProcessModel(final Origin origin, final String path, final List<Process> processes,
            final List<Participant> participants, final List<MessageFlow> messageFlows,
            final List<ProcessMessage> messages, final List<ProcessError> errors, final boolean hasLayout,
            final List<String> notes, final String text) {
        this(origin, path, processes, participants, messageFlows, messages, errors, hasLayout, notes, text, null);
    }

    /**
     * The line of an element of the file.
     *
     * @param id identifier of an element, flow, participant, message or error
     * @return its line; empty if unknown
     */
    public Optional<Integer> line(final String id) {
        return Optional.ofNullable(lines.get(id));
    }

    /**
     * Returns the name of the file without folders.
     *
     * @return the file name, e.g. {@code order.bpmn}
     */
    public String fileName() {
        final int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    /**
     * Finds a message by its identifier.
     *
     * @param id identifier or {@code null}
     * @return the message, if declared
     */
    public Optional<ProcessMessage> message(final String id) {
        return messages.stream().filter(message -> message.id().equals(id)).findFirst();
    }

    /**
     * Finds an error by its identifier.
     *
     * @param id identifier or {@code null}
     * @return the error, if declared
     */
    public Optional<ProcessError> error(final String id) {
        return errors.stream().filter(error -> error.id().equals(id)).findFirst();
    }

    /**
     * Tells whether a participant runs no process of the file: the processes a message flow reaches through it count
     * as outside.
     *
     * @param elementOrParticipant identifier of an element or participant
     * @return {@code true} for a participant without process
     */
    public boolean external(final String elementOrParticipant) {
        return participants.stream().anyMatch(participant -> participant.id().equals(elementOrParticipant)
            && participant.external());
    }

    /**
     * Where a model comes from.
     *
     * @param application name of the application the model belongs to
     * @param source      label of a further source of models of it, e.g. a repository; {@code null} for the code of
     *                    the application itself
     */
    public record Origin(String application, String source) {

        /**
         * Validates the components.
         *
         * @param application application; {@code null} becomes empty
         * @param source      source; blank becomes {@code null}
         */
        public Origin {
            application = application == null ? "" : application.strip();
            source = Work.blankToNull(source);
        }

        /**
         * Tells whether the model lies in a further source and not in the code of the application.
         *
         * @return {@code true} for a further source
         */
        public boolean further() {
            return source != null;
        }

        /**
         * Returns a label: the source or the application.
         *
         * @return the label
         */
        public String label() {
            return source != null ? source : application;
        }
    }
}
