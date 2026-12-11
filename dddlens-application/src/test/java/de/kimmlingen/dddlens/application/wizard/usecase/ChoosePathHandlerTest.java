package de.kimmlingen.dddlens.application.wizard.usecase;

import de.kimmlingen.dddlens.application.wizard.model.PathKind;
import de.kimmlingen.dddlens.application.wizard.port.in.ChoosePathUseCase.ChoosePathQuery;
import de.kimmlingen.dddlens.application.wizard.port.out.PathDialogPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ChoosePathHandler")
class ChoosePathHandlerTest {

    @TempDir
    private Path temp;

    private final List<Path> starts = new ArrayList<>();

    @Test
    @DisplayName("starts in the folder of a file or the nearest existing parent of a missing path")
    void shouldStartInNearestFolder() throws IOException {
        final Path folder = Files.createDirectories(temp.resolve("projekt"));
        final Path file = Files.writeString(folder.resolve("dddlens.yaml"), "x");
        final ChoosePathHandler handler = new ChoosePathHandler(dialog(true));

        assertThat(handler.execute(new ChoosePathQuery(PathKind.YAML_FILE, "t", file)))
            .contains(Path.of("chosen"));
        handler.execute(new ChoosePathQuery(PathKind.DIRECTORY, null, folder.resolve("fehlt/tiefer")));
        handler.execute(new ChoosePathQuery(PathKind.DIRECTORY, null, null));

        assertThat(starts).containsExactly(folder, folder, null);
        assertThat(new CheckPathDialogHandler(dialog(true)).execute()).isTrue();
    }

    @Test
    @DisplayName("opens nothing without dialog")
    void shouldOpenNothingWithoutDialog() {
        final ChoosePathHandler handler = new ChoosePathHandler(dialog(false));

        assertThat(new CheckPathDialogHandler(dialog(false)).execute()).isFalse();
        assertThat(handler.execute(new ChoosePathQuery(PathKind.DIRECTORY, "t", temp))).isEmpty();
        assertThat(starts).isEmpty();
    }

    private PathDialogPort dialog(final boolean available) {
        return new PathDialogPort() {
            @Override
            public boolean available() {
                return available;
            }

            @Override
            public Optional<Path> choose(final PathKind kind, final String title, final Path start) {
                starts.add(start);
                return Optional.of(Path.of("chosen"));
            }
        };
    }
}
