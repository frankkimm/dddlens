package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.RecordResult;
import java.util.Set;

/**
 * Records the outputs of a run of the open workspace as one commit in its repository, with exactly the files of the
 * workspace.
 */
public interface RecordStateUseCase {

    /**
     * Records the state.
     *
     * @param applications the applications of the run; empty for all
     * @param successful   {@code true} if every application of the run ended without failure
     * @param text         text of the user before the message; {@code null} for none
     * @return the commit or why there is none
     */
    RecordResult execute(Set<String> applications, boolean successful, String text);
}
