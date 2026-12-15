package de.kimmlingen.dddlens.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/**
 * A small Maven repository in a folder for the tests: the modules {@code dddlens-ui} and {@code dddlens-cli} of
 * dddlens in a version, which need {@code org.example:user:1.0}, whose dependency {@code org.example:lib} the POMs of
 * dddlens manage to version 2.0. Version 1.0 of the library is missing on purpose, so that a resolution without the
 * dependency management fails.
 */
final class TestRepository {

    private TestRepository() {
    }

    /**
     * Writes the repository.
     *
     * @param root    the folder of the repository
     * @param version the version of the modules of dddlens
     * @return the folder
     * @throws IOException if a file cannot be written
     */
    static Path write(final Path root, final String version) throws IOException {
        for (final String module : new String[] {"dddlens-ui", "dddlens-cli"}) {
            artifact(root, Launcher.GROUP, module, version, """
                <dependencyManagement><dependencies>
                  <dependency><groupId>org.example</groupId><artifactId>lib</artifactId><version>2.0</version></dependency>
                </dependencies></dependencyManagement>
                <dependencies>
                  <dependency><groupId>org.example</groupId><artifactId>user</artifactId><version>1.0</version></dependency>
                  <dependency><groupId>org.example</groupId><artifactId>tool</artifactId><version>1.0</version><scope>test</scope></dependency>
                </dependencies>
                """, true);
        }
        artifact(root, "org.example", "user", "1.0", """
            <dependencies>
              <dependency><groupId>org.example</groupId><artifactId>lib</artifactId><version>1.0</version></dependency>
            </dependencies>
            """, false);
        artifact(root, "org.example", "lib", "2.0", "", false);
        return root;
    }

    /**
     * Writes one artifact: its POM and a jar; the jar of a module of dddlens carries the class {@link FakeMain}.
     */
    private static void artifact(final Path root, final String group, final String artifact, final String version,
            final String body, final boolean main) throws IOException {
        final Path folder = Files.createDirectories(root.resolve(group.replace('.', '/')).resolve(artifact)
            .resolve(version));
        Files.writeString(folder.resolve(artifact + "-" + version + ".pom"), "<project>"
            + "<modelVersion>4.0.0</modelVersion><groupId>" + group + "</groupId><artifactId>" + artifact
            + "</artifactId><version>" + version + "</version>" + body + "</project>\n", StandardCharsets.UTF_8);
        try (OutputStream file = Files.newOutputStream(folder.resolve(artifact + "-" + version + ".jar"));
                JarOutputStream jar = new JarOutputStream(file)) {
            jar.putNextEntry(new JarEntry("META-INF/" + artifact + ".txt"));
            jar.write(artifact.getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
            if (main) {
                final String name = FakeMain.class.getName().replace('.', '/') + ".class";
                jar.putNextEntry(new JarEntry(name));
                try (InputStream in = FakeMain.class.getClassLoader().getResourceAsStream(name)) {
                    in.transferTo(jar);
                }
                jar.closeEntry();
            }
        }
    }

    /**
     * Writes a settings file of Maven whose mirror sends every request to a repository.
     *
     * @param file       the settings file
     * @param repository the URL of the repository
     * @return the file
     * @throws IOException if it cannot be written
     */
    static Path mirrorSettings(final Path file, final String repository) throws IOException {
        Files.writeString(file, """
            <settings>
              <mirrors>
                <mirror><id>company</id><mirrorOf>*</mirrorOf><url>%s</url></mirror>
              </mirrors>
            </settings>
            """.formatted(repository), StandardCharsets.UTF_8);
        return file;
    }
}
