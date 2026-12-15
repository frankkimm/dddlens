package de.kimmlingen.dddlens.domain.recording;

import java.util.List;
import java.util.Objects;

/**
 * Decides whether the outputs of a run are recorded as a commit and writes its message. A commit is made only after
 * a successful run that changed files, in a repository without an operation in progress and with an author.
 */
public final class RecordingPolicy {

    /**
     * Decides whether to commit.
     *
     * @param state      the repository
     * @param successful {@code true} if every application of the run ended without failure
     * @param changes    changed paths of the workspace
     * @return {@code null} to commit, otherwise why not
     */
    public Reason decide(final RepositoryState state, final boolean successful, final List<String> changes) {
        Objects.requireNonNull(state, "state");
        if (!state.available()) {
            return Reason.NO_REPOSITORY;
        }
        if (state.operation() != null) {
            return Reason.OPERATION_IN_PROGRESS;
        }
        if (!state.identity()) {
            return Reason.NO_IDENTITY;
        }
        if (!successful) {
            return Reason.RUN_FAILED;
        }
        if (changes == null || changes.isEmpty()) {
            return Reason.NOTHING_CHANGED;
        }
        return null;
    }

    /**
     * Writes the message of a commit: {@code dddlens: <application> @ <state>} for some applications, for all of
     * them {@code dddlens: <workspace> (<n> applications)} with one line per application in the body. A text of the
     * user comes first; a template of the workspace replaces the first line.
     *
     * @param workspace    name of the workspace
     * @param applications the recorded applications with their state
     * @param all          {@code true} if the run took all applications
     * @param text         text of the user; {@code null} for none
     * @param template     template with {@code {applications}}, {@code {revision}}, {@code {workspace}}; {@code null}
     *                     for the default
     * @return the message
     */
    public String message(final String workspace, final List<Recorded> applications, final boolean all,
            final String text, final String template) {
        final String states = String.join(", ", applications.stream().map(Recorded::line).toList());
        String subject;
        if (template != null) {
            subject = template.replace("{applications}", String.join(", ", applications.stream()
                .map(Recorded::application).toList()))
                .replace("{revision}", applications.size() == 1 ? applications.getFirst().state() : states)
                .replace("{workspace}", workspace);
        } else {
            subject = all ? "dddlens: " + workspace + " (" + applications.size() + " applications)"
                : "dddlens: " + states;
        }
        final StringBuilder message = new StringBuilder();
        if (text != null && !text.isBlank()) {
            message.append(text.strip()).append("\n\n");
        }
        message.append(subject);
        if (all && template == null) {
            message.append("\n\n").append(String.join("\n", applications.stream().map(Recorded::line).toList()));
        }
        return message.toString();
    }

    /**
     * An application with the state of its project.
     *
     * @param application name
     * @param state       e.g. the short commit of the project or its version
     */
    public record Recorded(String application, String state) {

        /**
         * Returns the line of the application in a message.
         *
         * @return e.g. {@code order @ 5f3e9a1}
         */
        String line() {
            return application + " @ " + state;
        }
    }

    /** Why nothing is recorded. */
    public enum Reason {
        /** Recording is switched off in the settings. */
        OFF,
        /** The workspace is in no repository, or Git is missing. */
        NO_REPOSITORY,
        /** A merge, rebase or similar is in progress. */
        OPERATION_IN_PROGRESS,
        /** Name or e-mail of the author are not set. */
        NO_IDENTITY,
        /** An application of the run failed, or its system overview could not be written. */
        RUN_FAILED,
        /** The run changed no file. */
        NOTHING_CHANGED
    }
}
