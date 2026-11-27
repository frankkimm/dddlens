package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two runs on unchanged input produce byte-identical text outputs without absolute paths.
 */
@DisplayName("Determinism")
class DeterminismAcceptanceTest {

    private static final Set<String> TEXT = Set.of(".nomnoml", ".puml", ".html", ".md");

    @Test
    @DisplayName("two runs produce identical outputs")
    void shouldProduceIdenticalOutputs() throws IOException {
        Examples.run("order-yaml", "determinism-1", false);
        Examples.run("order-yaml", "determinism-2", false);

        GoldenFiles.assertSameContent(Examples.output("determinism-1"), Examples.output("determinism-2"), TEXT);
        final String absolute = Examples.classes("order-yaml").toAbsolutePath().toString();
        try (Stream<Path> files = Files.walk(Examples.output("determinism-1"))) {
            for (final Path file : files.filter(Files::isRegularFile)
                .filter(file -> TEXT.stream().anyMatch(extension -> file.toString().endsWith(extension)))
                .toList()) {
                assertThat(Files.readString(file)).as(file.toString()).doesNotContain(absolute);
            }
        }
    }

    @Test
    @DisplayName("the order of the class files and of the class path does not change the diagrams")
    void shouldProduceIdenticalDiagramsForAnyInputOrder() throws IOException {
        final List<Path> classpath = new ArrayList<>(Examples.classpath());
        new DddlensRunner().run(new DddlensRequest(Examples.classes("order-adapters").getParent().getParent().resolve("dddlens.yaml"),
            List.of(Examples.classes("order-adapters")), classpath, Examples.output("order-1"), false));
        Collections.reverse(classpath);
        new DddlensRunner().run(new DddlensRequest(Examples.classes("order-adapters").getParent().getParent().resolve("dddlens.yaml"),
            List.of(Examples.classes("order-adapters")), classpath, Examples.output("order-2"), false));

        GoldenFiles.assertSameContent(Examples.output("order-1"), Examples.output("order-2"), TEXT);
    }
}
