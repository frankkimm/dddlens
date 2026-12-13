package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.diagrams.port.out.RendererProvisionPort;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs dddlens on its own modules with its own configuration {@code src/dddlens/dddlens.yaml}, as the self description
 * in the showcase does, for the checks that stay in the build: the parts and their dependencies and the overview
 * image.
 */
final class SelfDescription {

    /** Root folder of the dddlens repository. */
    static final Path ROOT = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize().getParent();

    /** The workspace file of the self description, the only place that says what belongs to it. */
    static final Path WORKSPACE = ROOT.resolve("src/dddlens/dddlens-workspace.yaml");

    /** Modules of the build the self description leaves out ({@code excludeModules} of its workspace). */
    static final List<String> EXCLUDED = excluded();

    /**
     * Modules of dddlens described by the self description, in the order of the reactor: as dddlens takes them from
     * the workspace file, every module of the root POM with sources except those it excludes.
     */
    static final List<String> MODULES = modules();

    /**
     * Mutual uses of areas known and accepted: the architecture model holds the adapter model and the partitioning,
     * placements carry the abbreviation of the area, and display options of the diagrams reach into the adapter
     * model, and the rules of the architecture profiles hold as convention in every build of the model; the areas in
     * turn use the model. A new mutual use fails the build.
     */
    static final List<String> KNOWN_MUTUAL_USES = List.of(
        "PARTITION_MUTUAL_DEPENDENCY [Adapter model, Diagrams]",
        "PARTITION_MUTUAL_DEPENDENCY [Adapter model, Role model]",
        "PARTITION_MUTUAL_DEPENDENCY [Analysis, Role model]",
        "PARTITION_MUTUAL_DEPENDENCY [Diagrams, Role model]",
        "PARTITION_MUTUAL_DEPENDENCY [Parts, Role model]");

    private SelfDescription() {
    }

    private static List<String> modules() {
        try {
            final String pom = Files.readString(ROOT.resolve("pom.xml"), StandardCharsets.UTF_8);
            final List<String> modules = new ArrayList<>();
            final Matcher module = Pattern.compile("<module>([^<]+)</module>").matcher(pom);
            while (module.find()) {
                final String name = module.group(1).strip();
                if (!EXCLUDED.contains(name) && Files.isDirectory(ROOT.resolve(name).resolve("src/main/java"))) {
                    modules.add(name);
                }
            }
            return List.copyOf(modules);
        } catch (final IOException e) {
            throw new UncheckedIOException("cannot read the modules of the self description", e);
        }
    }

    private static List<String> excluded() {
        try {
            final Matcher excluded = Pattern.compile("excludeModules:\\s*\\[([^\\]]*)]")
                .matcher(Files.readString(WORKSPACE, StandardCharsets.UTF_8));
            return excluded.find()
                ? List.of(excluded.group(1).split(",")).stream().map(String::strip).toList() : List.of();
        } catch (final IOException e) {
            throw new UncheckedIOException("cannot read the workspace of the self description", e);
        }
    }

    /**
     * Returns the configuration of the self description.
     *
     * @return the text of {@code src/dddlens/dddlens.yaml}
     * @throws IOException if it cannot be read
     */
    static String configuration() throws IOException {
        return Files.readString(ROOT.resolve("src/dddlens/dddlens.yaml"), StandardCharsets.UTF_8);
    }

    /**
     * Returns the class folders of the modules.
     *
     * @return the folders {@code target/classes}
     */
    static List<Path> classes() {
        return MODULES.stream().map(module -> ROOT.resolve(module).resolve("target/classes")).toList();
    }

    /**
     * Runs the self description in strict mode.
     *
     * @param configuration text of the configuration
     * @param renderers     renderers of the images
     * @param name          name of the output folder below {@code target/acceptance}
     * @return the result
     * @throws IOException if the configuration cannot be written
     */
    static GenerationResult run(final String configuration, final RendererProvisionPort renderers, final String name)
            throws IOException {
        final Path config = Examples.output(name).getParent().resolve(name + ".yaml");
        Files.createDirectories(config.getParent());
        // The configuration names packages relative to the base package only; written next to the output, it reads
        // the same as at its own place.
        Files.writeString(config, configuration, StandardCharsets.UTF_8);
        return new DddlensRunner(new MimaArtifactResolutionAdapter(), renderers).run(new DddlensRequest(config,
            classes(), classpath(), Examples.output(name), true, "dddlens", DddlensRunner.version()));
    }

    /**
     * Checks that the only findings are the known mutual uses of areas.
     *
     * @param findings findings of a run
     */
    static void assertOnlyKnownMutualUses(final List<Finding> findings) {
        // Hints on open ends of the use case views are expected: dddlens describes itself without its adapters.
        assertThat(findings).filteredOn(finding -> finding.category() != FindingCategory.USE_CASE_CHAIN_OPEN)
            .extracting(finding -> finding.category() + " " + finding.arguments())
            .as("only the known mutual uses of areas; a new finding fails here")
            .containsExactlyInAnyOrderElementsOf(KNOWN_MUTUAL_USES);
    }

    /**
     * Replaces a line of the configuration and fails if the line is not there, so that a changed configuration does
     * not silently weaken a test.
     *
     * @param configuration text of the configuration
     * @param line          the exact line
     * @param replacement   its replacement
     * @return the changed text
     */
    static String replaceLine(final String configuration, final String line, final String replacement) {
        assertThat(configuration.lines()).as("line of src/dddlens/dddlens.yaml").contains(line);
        return configuration.lines().map(each -> each.equals(line) ? replacement : each)
            .reduce((first, second) -> first + "\n" + second).orElseThrow() + "\n";
    }

    private static List<Path> classpath() {
        return Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
            .filter(entry -> !entry.isBlank())
            .map(Path::of)
            .toList();
    }
}
