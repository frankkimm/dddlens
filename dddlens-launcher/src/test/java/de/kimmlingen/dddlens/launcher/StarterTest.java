package de.kimmlingen.dddlens.launcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Start of a main class in a class loader of its own.
 */
@DisplayName("Start of dddlens in a class loader of its own")
class StarterTest {

    private ClassLoader context;

    @AfterEach
    void restore() {
        if (context != null) {
            Thread.currentThread().setContextClassLoader(context);
        }
        System.clearProperty(FakeMain.ARGS);
        System.clearProperty(FakeMain.LOADER);
    }

    /**
     * A jar with the main class, below target: the class loader keeps it open, which would stop a temporary folder
     * from being removed on Windows.
     */
    private static Path jar() throws IOException {
        final Path folder = Files.createTempDirectory(Files.createDirectories(Path.of("target", "starter-test")),
            "repository");
        TestRepository.write(folder, "1.0.0");
        return folder.resolve("de/kimmlingen/dddlens/dddlens-ui/1.0.0/dddlens-ui-1.0.0.jar");
    }

    @Test
    @DisplayName("calls main with the arguments in a class loader below the platform class loader, also the context "
        + "class loader")
    void shouldStartIsolated() throws Exception {
        context = Thread.currentThread().getContextClassLoader();

        Starter.isolated().start(FakeMain.class.getName(), List.of(jar()), new String[] {"run", "x"});

        assertThat(System.getProperty(FakeMain.ARGS)).isEqualTo("run x");
        assertThat(System.getProperty(FakeMain.LOADER)).isEqualTo("dddlens < platform context true");
    }

    @Test
    @DisplayName("passes on what main throws")
    void shouldPassOnTheFailure() throws IOException {
        context = Thread.currentThread().getContextClassLoader();
        final Path jar = jar();

        assertThatThrownBy(() -> Starter.isolated().start(FakeMain.class.getName(), List.of(jar),
            new String[] {"fail"})).isInstanceOf(IllegalStateException.class).hasMessage("failed on purpose");
        assertThatThrownBy(() -> Starter.isolated().start("org.example.Missing", List.of(jar), new String[0]))
            .isInstanceOf(ClassNotFoundException.class);
    }
}
