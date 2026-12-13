package de.kimmlingen.dddlens.application.exploration.usecase;

import de.kimmlingen.dddlens.application.exploration.model.Ide;
import de.kimmlingen.dddlens.application.exploration.model.MachineFolder;
import de.kimmlingen.dddlens.application.exploration.model.MachineSettings;
import de.kimmlingen.dddlens.application.exploration.model.StartScripts;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase.Action;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase.Command;
import de.kimmlingen.dddlens.application.exploration.port.in.ManageMachineUseCase.Result;
import de.kimmlingen.dddlens.application.exploration.port.out.MachineFolderPort;
import de.kimmlingen.dddlens.application.exploration.port.out.MachineSettingsPort;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

@DisplayName("ManageMachineHandler")
class ManageMachineHandlerTest {

    private static final Path HOME = Path.of("/home/u/.dddlens");

    private final Settings settings = new Settings();

    private final Folder folder = new Folder();

    private final ManageMachineHandler handler = new ManageMachineHandler(settings, folder);

    @Test
    @DisplayName("shows the settings and the folder")
    void shouldShow() {
        final Result result = handler.execute(new Command(Action.SHOW));

        assertThat(result.settings()).isEqualTo(MachineSettings.NONE);
        assertThat(result.folder().home()).isEqualTo(HOME);
        assertThat(folder.actions).isEmpty();
    }

    @Test
    @DisplayName("keeps another Maven repository and central folder and leaves what the command leaves")
    void shouldChange() {
        settings.kept = new MachineSettings("/usr/bin/dot", null, null, "/old/m2", null);

        final Result result = handler.execute(new Command(Action.CHANGE, null, "/data/dddlens"));

        assertThat(result.settings()).isEqualTo(new MachineSettings("/usr/bin/dot", null, null, "/old/m2",
            "/data/dddlens"));
        assertThat(handler.execute(new Command(Action.CHANGE, "", null)).settings().mavenRepository()).isNull();
        assertThat(settings.kept.home()).isEqualTo("/data/dddlens");
    }

    @Test
    @DisplayName("empties the cache and writes the start scripts through the folder")
    void shouldClearAndInstall() {
        assertThat(handler.execute(new Command(Action.CLEAR_CACHE)).folder().cacheBytes()).isZero();
        final Result installed = handler.execute(new Command(Action.INSTALL_SCRIPTS));

        assertThat(installed.folder().scripts().written()).containsExactly(HOME.resolve("bin/dddlens"));
        assertThat(folder.actions).containsExactly("clear", "install");
        assertThatNullPointerException().isThrownBy(() -> new Command(null));
    }

    private static final class Settings implements MachineSettingsPort {

        private MachineSettings kept = MachineSettings.NONE;

        @Override
        public MachineSettings read() {
            return kept;
        }

        @Override
        public void write(final MachineSettings changed) {
            kept = changed;
        }

        @Override
        public Optional<Path> graphvizDot() {
            return Optional.empty();
        }

        @Override
        public Optional<Path> program(final Ide ide) {
            return Optional.empty();
        }

        @Override
        public Path location() {
            return HOME.resolve("settings.yaml");
        }
    }

    private static final class Folder implements MachineFolderPort {

        private final List<String> actions = new ArrayList<>();

        private long bytes = 42;

        @Override
        public MachineFolder describe() {
            return new MachineFolder(HOME, "default", HOME.resolve("cache"), bytes, Path.of("/home/u/.m2/repository"),
                new StartScripts(HOME.resolve("bin"), List.of(), "export PATH", false));
        }

        @Override
        public MachineFolder clearCache() {
            actions.add("clear");
            bytes = 0;
            return describe();
        }

        @Override
        public StartScripts installStartScripts() {
            actions.add("install");
            return new StartScripts(HOME.resolve("bin"), List.of(HOME.resolve("bin/dddlens")), "export PATH", false);
        }
    }
}
