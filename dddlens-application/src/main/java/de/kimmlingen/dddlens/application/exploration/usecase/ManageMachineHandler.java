package de.kimmlingen.dddlens.application.exploration.usecase;

import de.kimmlingen.dddlens.application.exploration.model.MachineFolder;
import de.kimmlingen.dddlens.application.exploration.model.MachineSettings;
import de.kimmlingen.dddlens.application.exploration.model.StartScripts;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase;
import de.kimmlingen.dddlens.application.exploration.port.out.MachineFolderPort;
import de.kimmlingen.dddlens.application.exploration.port.out.MachineSettingsPort;
import java.util.Objects;

/**
 * Shows and changes the central folder of dddlens and the local Maven repository: a change is kept in the settings of
 * this computer, the cache is emptied and the start scripts are written by the folder itself.
 */
public class ManageMachineHandler implements ManageMachineUseCase {

    private final MachineSettingsPort settings;
    private final MachineFolderPort folder;

    /**
     * Creates the handler.
     *
     * @param settings the settings of this computer
     * @param folder   the central folder
     */
    public ManageMachineHandler(final MachineSettingsPort settings, final MachineFolderPort folder) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.folder = Objects.requireNonNull(folder, "folder");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Result execute(final Command command) {
        return switch (command.action()) {
            case SHOW -> new Result(settings.read(), folder.describe());
            case CHANGE -> {
                MachineSettings changed = settings.read();
                if (command.mavenRepository() != null) {
                    changed = changed.withMavenRepository(command.mavenRepository());
                }
                if (command.home() != null) {
                    changed = changed.withHome(command.home());
                }
                settings.write(changed);
                yield new Result(changed, folder.describe());
            }
            case CLEAR_CACHE -> new Result(settings.read(), folder.clearCache());
            case INSTALL_SCRIPTS -> {
                final StartScripts scripts = folder.installStartScripts();
                final MachineFolder described = folder.describe();
                yield new Result(settings.read(), new MachineFolder(described.home(), described.origin(),
                    described.cache(), described.cacheBytes(), described.mavenRepository(), scripts));
            }
        };
    }
}
