package de.kimmlingen.dddlens.bootstrap;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Check of the repository of the image")
class RepositoryCheckTest {

    @TempDir
    private Path directory;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    @Test
    @DisplayName("resolves every listed coordinate offline from the given repository only")
    void shouldResolveOfflineFromTheRepository() throws IOException {
        final List<RepositorySettings> seen = new ArrayList<>();
        final int code = RepositoryCheck.run(new String[] {directory.resolve("repository").toString(),
            list("# modules\ncom.example:module:1.0\n\ncom.example:renderer:1.0\n").toString()},
            (analysis, classpath, settings) -> {
                seen.add(settings);
                assertThat(settings.settings()).content().contains("<offline>true</offline>");
                return new AnalysisInput(List.of(directory), List.of(directory, directory));
            }, print(out), print(err));

        assertThat(code).isZero();
        assertThat(seen).hasSize(2).allSatisfy(settings -> assertThat(settings.localRepository())
            .isEqualTo(directory.resolve("repository").toAbsolutePath()));
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("ok com.example:module:1.0 (3 artifacts)",
            "all 2 coordinates resolve");
    }

    @Test
    @DisplayName("names every coordinate that is missing and fails, and rejects wrong arguments")
    void shouldNameTheMissingCoordinates() throws IOException {
        final int code = RepositoryCheck.run(new String[] {directory.toString(),
            list("com.example:module:1.0\ncom.example:missing:1.0\n").toString()},
            (analysis, classpath, settings) -> {
                if (analysis.getFirst().artifactId().equals("missing")) {
                    throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS, "not in the repository");
                }
                return new AnalysisInput(List.of(directory), List.of());
            }, print(out), print(err));

        assertThat(code).isEqualTo(1);
        assertThat(err.toString(StandardCharsets.UTF_8)).contains("missing com.example:missing:1.0",
            "1 of 2 coordinates");
        assertThat(RepositoryCheck.run(new String[0], null, print(out), print(err))).isEqualTo(2);
    }

    private Path list(final String content) throws IOException {
        return Files.writeString(directory.resolve("list.txt"), content, StandardCharsets.UTF_8);
    }

    private static PrintStream print(final ByteArrayOutputStream stream) {
        return new PrintStream(stream, true, StandardCharsets.UTF_8);
    }
}
