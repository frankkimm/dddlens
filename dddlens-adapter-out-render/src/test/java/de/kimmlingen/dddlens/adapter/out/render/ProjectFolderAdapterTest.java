package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.wizard.port.out.ProjectFolderPort.Folder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Looks at folders created in the test.
 */
@DisplayName("ProjectFolderAdapter")
class ProjectFolderAdapterTest {

    private final ProjectFolderAdapter adapter = new ProjectFolderAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("tells a Maven project, a Gradle build in Groovy or Kotlin and a folder without build apart")
    void shouldTellTheBuildOfAFolder() throws IOException {
        final Path maven = Files.createDirectories(dir.resolve("maven"));
        Files.writeString(maven.resolve("pom.xml"), "<project/>");
        final Path groovy = Files.createDirectories(dir.resolve("groovy"));
        Files.writeString(groovy.resolve("build.gradle"), "plugins { id 'java' }");
        final Path kotlin = Files.createDirectories(dir.resolve("kotlin"));
        Files.writeString(kotlin.resolve("settings.gradle.kts"), "include(\"app\")");
        final Path plain = Files.createDirectories(dir.resolve("plain"));

        assertThat(adapter.inspect(maven)).extracting(Folder::maven, Folder::gradle).containsExactly(true, false);
        assertThat(adapter.inspect(groovy)).extracting(Folder::maven, Folder::gradle).containsExactly(false, true);
        assertThat(adapter.inspect(kotlin)).extracting(Folder::maven, Folder::gradle).containsExactly(false, true);
        assertThat(adapter.inspect(plain)).extracting(Folder::exists, Folder::maven, Folder::gradle)
            .containsExactly(true, false, false);
        assertThat(adapter.inspect(dir.resolve("missing")).exists()).isFalse();
    }
}
