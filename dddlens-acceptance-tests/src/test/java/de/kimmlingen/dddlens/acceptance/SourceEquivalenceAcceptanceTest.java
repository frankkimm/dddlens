package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Facts from sources equal facts from classes: every example and the self description are documented once from
 * the classes of the reactor build and once from their sources, and all text outputs agree apart from the basis.
 */
@Tag("slow")
@DisplayName("Sources and classes give the same documentation")
class SourceEquivalenceAcceptanceTest {

    private static final Path ROOT = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize().getParent();

    private static final Path WORK = Path.of("target/acceptance/equivalence").toAbsolutePath();

    /** Text outputs compared between both ways. */
    private static final Set<String> TEXTS = Set.of(".json", ".md", ".puml", ".nomnoml");

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"order-yaml", "order-adapters", "order-mixed", "order-markers", "order-application-only",
        "payment", "shop-contexts", "library-layered", "order-spring", "billing-spring", "library-contexts",
        "library-layered-clients"})
    @DisplayName("an example, including roles from DLC markers and jMolecules and the foreign keys of Liquibase")
    void shouldAgreeForExample(final String example) throws IOException {
        final Path project = ROOT.resolve("dddlens-examples").resolve(example);
        final String application = """
                directory: %s
                config: %s
            """.formatted(slashes(project), slashes(project.resolve("dddlens.yaml")));

        assertSameOutputs(example, application, List.of());
    }

    @Test
    @DisplayName("the self description with all its modules")
    void shouldAgreeForSelfDescription() throws IOException {
        final StringBuilder analysis = new StringBuilder("    analysis:\n");
        SelfDescription.MODULES.forEach(module -> analysis.append("      - de.kimmlingen.dddlens:")
            .append(module).append('\n'));
        final String application = """
                directory: %s
                config: %s
                strict: true
                excludeModules: [%s]
            """.formatted(slashes(ROOT), slashes(ROOT.resolve("src/dddlens/dddlens.yaml")),
            String.join(", ", SelfDescription.EXCLUDED)) + analysis;

        assertSameOutputs("self", application, List.of());
    }

    private static void assertSameOutputs(final String name, final String application, final List<String> ignored)
            throws IOException {
        final ApplicationResult classes = run(name, "classes", application);
        final ApplicationResult sources = run(name, "sources", application);

        assertThat(classes.failure()).as("from classes").isNull();
        assertThat(sources.failure()).as("from sources").isNull();
        assertSameTexts(classes.outputDirectory(), sources.outputDirectory(), ignored);
        // The system overview with its interfaces, channels and database agrees as well.
        assertSameTexts(WORK.resolve(name).resolve("classes").resolve("system"),
            WORK.resolve(name).resolve("sources").resolve("system"), List.of());
    }

    private static void assertSameTexts(final Path first, final Path second, final List<String> ignored)
            throws IOException {
        final List<String> files = texts(first);
        assertThat(files).as("files of " + first).isNotEmpty();
        assertThat(texts(second)).as("files").containsExactlyElementsOf(files);
        final List<String> differing = new ArrayList<>();
        for (final String file : files) {
            if (!ignored.contains(file) && !content(first.resolve(file)).equals(content(second.resolve(file)))) {
                differing.add(file);
            }
        }
        assertThat(differing).as("files that differ").isEmpty();
    }

    private static ApplicationResult run(final String name, final String source, final String application)
            throws IOException {
        final Path folder = WORK.resolve(name).resolve(source);
        final Path workspace = folder.resolve("dddlens-workspace.yaml");
        Files.createDirectories(folder);
        Files.writeString(workspace, """
            version: 1
            applications:
              - name: %s
                source: %s
                output: out
            """.formatted(name, source) + application, StandardCharsets.UTF_8);
        // Only the texts are compared; the images would be rendered twice per application for nothing.
        final WorkspaceResult result = new DddlensRunner(new MimaArtifactResolutionAdapter(),
            new PlaceholderRenderers()).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null));
        return result.applications().getFirst();
    }

    /**
     * Content without the basis, which names how the facts were read, and without the source lines of the calls of a
     * use case: javac and the Eclipse compiler give a call over several lines the line of the method name or of the
     * start of the expression, so the lines may differ by one or be missing.
     */
    private static String content(final Path file) throws IOException {
        final String text = Files.readString(file, StandardCharsets.UTF_8);
        if (file.toString().endsWith(".json")) {
            return text.replaceAll("(?s)\\n  \"basis\" ?: \\{.*?\\n  \\},", "")
                .replaceAll(",\\s*\\n\\s*\"line\" ?: ?\\d+", "");
        }
        // The section on the basis closes a report and differs on purpose.
        return text.replaceAll("(?s)\\n\\n## (Basis|Grundlage)\\n.*\\z", "");
    }

    private static List<String> texts(final Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile)
                .filter(file -> TEXTS.stream().anyMatch(file.toString()::endsWith))
                .map(file -> root.relativize(file).toString().replace('\\', '/'))
                .collect(Collectors.toCollection(TreeSet::new)).stream().toList();
        }
    }

    private static String slashes(final Path path) {
        return path.toString().replace('\\', '/');
    }
}
