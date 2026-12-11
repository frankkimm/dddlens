package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Runs dddlens on the example applications with the same composition root as the Maven plugin.
 */
final class Examples {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"));

    private static final Path OUTPUT = Path.of(System.getProperty("acceptance.output", "target/acceptance"));

    private Examples() {
    }

    /**
     * Runs dddlens on an example.
     *
     * @param example folder of the example, e.g. {@code order-yaml}
     * @param output  name of the output folder below {@code target/acceptance}
     * @param strict  strict mode
     * @return the result
     */
    static GenerationResult run(final String example, final String output, final boolean strict) {
        return run(example, "dddlens.yaml", output, strict);
    }

    /**
     * Runs dddlens on an example with a specific configuration file.
     *
     * @param example folder of the example
     * @param config  configuration file in the example folder
     * @param output  name of the output folder below {@code target/acceptance}
     * @param strict  strict mode
     * @return the result
     */
    static GenerationResult run(final String example, final String config, final String output,
            final boolean strict) {
        final Path base = EXAMPLES.resolve(example);
        final Path classes = base.resolve("target/classes");
        if (!Files.isDirectory(classes)) {
            throw new IllegalStateException("Example not built: " + classes);
        }
        return new DddlensRunner().run(new DddlensRequest(base.resolve(config), List.of(classes),
            testClasspath(), OUTPUT.resolve(output), strict));
    }

    /**
     * Runs dddlens for an example with a configuration and the name of the application, as the Maven plugin passes
     * it.
     *
     * @param example folder of the example
     * @param config  configuration file, relative to the example or absolute
     * @param output  output folder below the acceptance folder
     * @param name    name of the application
     * @return the result of the run
     */
    static GenerationResult runNamed(final String example, final String config, final String output,
            final String name) {
        final Path base = EXAMPLES.resolve(example);
        return new DddlensRunner().run(new DddlensRequest(base.resolve(config), List.of(base.resolve("target/classes")),
            testClasspath(), OUTPUT.resolve(output), false, name, "1.0.0"));
    }

    /**
     * Runs dddlens on an example of several Maven modules, with the classes of every module as an analysed entry.
     *
     * @param example folder of the example, e.g. {@code order-modules}
     * @param output  name of the output folder below {@code target/acceptance}
     * @param strict  strict mode
     * @return the result
     */
    static GenerationResult runModules(final String example, final String output, final boolean strict) {
        final Path base = EXAMPLES.resolve(example);
        return new DddlensRunner().run(new DddlensRequest(base.resolve("dddlens.yaml"), moduleClasses(base),
            testClasspath(), OUTPUT.resolve(output), strict));
    }

    /**
     * Builds the architecture model of an example of several Maven modules without rendering anything.
     *
     * @param example folder of the example
     * @return model and configuration
     */
    static BuildModelResult buildModules(final String example) {
        return buildModules(example, "dddlens.yaml");
    }

    /**
     * Builds the architecture model of an example of several Maven modules with a configuration, without rendering
     * anything.
     *
     * @param example folder of the example
     * @param config  configuration file, relative to the example
     * @return model and configuration
     */
    static BuildModelResult buildModules(final String example, final String config) {
        final Path base = EXAMPLES.resolve(example);
        return new DddlensRunner().buildModel(new DddlensRequest(base.resolve(config), moduleClasses(base),
            testClasspath(), OUTPUT.resolve("modules-model-only"), false));
    }

    /**
     * Returns the class folders of the modules of an example of several Maven modules.
     *
     * @param example folder of the example
     * @return the class folders, sorted
     */
    static List<Path> moduleClasses(final String example) {
        return moduleClasses(EXAMPLES.resolve(example));
    }

    private static List<Path> moduleClasses(final Path base) {
        // modules directly below the example and below an aggregating module of it
        try (var modules = Files.walk(base, 2)) {
            final List<Path> classes = modules.filter(module -> !module.equals(base)
                && !module.getFileName().toString().equals("target") && !module.getParent().getFileName().toString()
                    .equals("target")).map(module -> module.resolve("target/classes"))
                .filter(Files::isDirectory).sorted().toList();
            if (classes.size() < 2) {
                throw new IllegalStateException("Example not built: " + base);
            }
            return classes;
        } catch (final IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /**
     * Runs dddlens for an example of several Maven modules with a configuration and the name of the application.
     *
     * @param example folder of the example
     * @param config  configuration file, relative to the example or absolute
     * @param output  output folder below the acceptance folder
     * @param name    name of the application
     * @return the result of the run
     */
    static GenerationResult runModulesNamed(final String example, final String config, final String output,
            final String name) {
        final Path base = EXAMPLES.resolve(example);
        return new DddlensRunner().run(new DddlensRequest(base.resolve(config), moduleClasses(base), testClasspath(),
            OUTPUT.resolve(output), false, name, "1.0.0"));
    }

    /**
     * Builds the architecture model of an example without rendering anything.
     *
     * @param example folder of the example
     * @return model and configuration
     */
    static BuildModelResult buildModel(final String example) {
        final Path base = EXAMPLES.resolve(example);
        return new DddlensRunner().buildModel(new DddlensRequest(base.resolve("dddlens.yaml"),
            List.of(base.resolve("target/classes")), testClasspath(), OUTPUT.resolve("adapter-model-only"), false));
    }

    /**
     * Reads a written diagram without the abbreviations of layer and module in front of the class names, for checks
     * of the content; the abbreviations themselves are checked by the golden files.
     *
     * @param file the file
     * @return the text without abbreviations
     * @throws IOException if the file cannot be read
     */
    static String readWithoutOrigin(final Path file) throws IOException {
        return Files.readString(file).replaceAll("⟦[^⟧]*⟧ ", "");
    }

    /**
     * Returns the output directory of a run.
     *
     * @param output name of the output folder
     * @return the directory
     */
    static Path output(final String output) {
        return OUTPUT.resolve(output);
    }

    /**
     * Returns the class directory of an example.
     *
     * @param example folder of the example
     * @return the directory
     */
    static Path classes(final String example) {
        return EXAMPLES.resolve(example).resolve("target/classes");
    }

    /**
     * Returns the class path of the tests, which resolves the types the examples refer to.
     *
     * @return the class path entries
     */
    static List<Path> classpath() {
        return testClasspath();
    }

    private static List<Path> testClasspath() {
        return Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
            .filter(entry -> !entry.isBlank())
            .map(Path::of)
            .toList();
    }
}
