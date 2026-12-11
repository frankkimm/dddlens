package de.kimmlingen.dddlens.application.recording.usecase;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.recording.port.in.LoadSettingsUseCase;
import de.kimmlingen.dddlens.application.recording.service.SettingsService;
import java.util.Objects;

/**
 * Loads the settings of the web UI.
 */
public class LoadSettingsHandler implements LoadSettingsUseCase {

    private final SettingsService settings;

    /**
     * Creates the handler.
     *
     * @param settings settings of the web UI
     */
    public LoadSettingsHandler(final SettingsService settings) {
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.Settings execute() {
        return settings.settings();
    }
}
