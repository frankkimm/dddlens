package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.recording.model.SettingsCommand;
import de.kimmlingen.dddlens.application.recording.port.in.ChangeSettingsUseCase;
import de.kimmlingen.dddlens.application.recording.service.SettingsService;
import java.util.Objects;

/**
 * Saves the settings of the web UI.
 */
public class ChangeSettingsHandler implements ChangeSettingsUseCase {

    private final SettingsService settings;

    /**
     * Creates the handler.
     *
     * @param settings settings of the web UI
     */
    public ChangeSettingsHandler(final SettingsService settings) {
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.Settings execute(final SettingsCommand command) {
        return settings.change(command);
    }
}
