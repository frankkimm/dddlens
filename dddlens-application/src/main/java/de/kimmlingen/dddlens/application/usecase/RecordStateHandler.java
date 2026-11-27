package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.model.view.RecordResult;
import de.kimmlingen.dddlens.application.port.in.RecordStateUseCase;
import de.kimmlingen.dddlens.application.service.RecordingService;
import java.util.Objects;
import java.util.Set;

/**
 * Records the state of the workspace as a commit.
 */
public class RecordStateHandler implements RecordStateUseCase {

    private final RecordingService recording;

    /**
     * Creates the handler.
     *
     * @param recording recording in the repository of the workspace
     */
    public RecordStateHandler(final RecordingService recording) {
        this.recording = Objects.requireNonNull(recording, "recording");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public RecordResult execute(final Set<String> applications, final boolean successful, final String text) {
        return recording.record(applications, successful, text);
    }
}
