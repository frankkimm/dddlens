package de.kimmlingen.dddlens.adapter.out.deployment.helm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import de.kimmlingen.dddlens.adapter.out.deployment.YamlDocuments;
import de.kimmlingen.dddlens.spi.deployment.RenderResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The charts a chart depends on that are not at hand: Helm only renders a chart whose dependencies lie in its folder
 * {@code charts/}, as a folder or an archive. A copy of the chart without them can still be rendered; what the chart
 * itself needs of them is then missing, and Helm says so.
 */
final class ChartDependencies {

    private static final String DESCRIPTOR = "Chart.yaml";
    /** Where charts of {@code apiVersion: v1} name their dependencies. */
    private static final String REQUIREMENTS = "requirements.yaml";
    private static final ObjectMapper MAPPER = new ObjectMapper(new YAMLFactory()
        .disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER));

    private ChartDependencies() {
    }

    /**
     * The dependencies of a chart that are not in its folder {@code charts/}.
     *
     * @param chart the folder of the chart
     * @return the missing dependencies in the order the chart names them; empty for a chart without any
     */
    static List<RenderResult.Dependency> missing(final Path chart) {
        final List<RenderResult.Dependency> result = new ArrayList<>();
        for (final Map<?, ?> dependency : declared(chart)) {
            final String name = YamlDocuments.text(dependency, "name");
            if (name != null && !name.isBlank() && !present(chart.resolve("charts"), name)) {
                result.add(new RenderResult.Dependency(name, YamlDocuments.text(dependency, "version"),
                    YamlDocuments.text(dependency, "repository")));
            }
        }
        return result;
    }

    /**
     * Copies a chart into a folder without the given dependencies: they are left out of {@code Chart.yaml} and
     * {@code requirements.yaml}, and the lock files, which name them, are not copied.
     *
     * @param chart   the folder of the chart
     * @param omitted the dependencies to leave out
     * @param target  an empty folder; the copy lies in it under the name of the chart folder
     * @return the folder of the copy
     */
    static Path copyWithout(final Path chart, final List<RenderResult.Dependency> omitted, final Path target) {
        final Set<String> names = omitted.stream().map(RenderResult.Dependency::name).collect(Collectors.toSet());
        final Path copy = target.resolve(chart.getFileName().toString());
        try (Stream<Path> files = Files.walk(chart)) {
            for (final Path file : files.sorted().toList()) {
                final Path relative = chart.relativize(file);
                final Path to = copy.resolve(relative.toString());
                if (Files.isDirectory(file)) {
                    Files.createDirectories(to);
                } else if (!relative.toString().matches("(Chart|requirements)\\.lock")) {
                    Files.copy(file, to);
                }
            }
            for (final String descriptor : List.of(DESCRIPTOR, REQUIREMENTS)) {
                final Path file = copy.resolve(descriptor);
                if (Files.isRegularFile(file)) {
                    rewrite(file, names);
                }
            }
            return copy;
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Deletes a folder with everything in it, as far as possible: a file another program still holds stays in the
     * temporary folder of the system.
     *
     * @param folder the folder; nothing happens if it is {@code null} or does not exist
     * @return {@code true} if the folder is gone
     */
    static boolean delete(final Path folder) {
        if (folder == null || !Files.exists(folder)) {
            return true;
        }
        try (Stream<Path> files = Files.walk(folder)) {
            for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
            return true;
        } catch (final IOException | UncheckedIOException e) {
            return false;
        }
    }

    /** The dependencies a chart declares, from {@code Chart.yaml} and {@code requirements.yaml}. */
    private static List<Map<?, ?>> declared(final Path chart) {
        final List<Map<?, ?>> result = new ArrayList<>();
        for (final String descriptor : List.of(DESCRIPTOR, REQUIREMENTS)) {
            read(chart.resolve(descriptor)).ifPresent(tree -> YamlDocuments.list(tree, "dependencies").stream()
                .filter(Map.class::isInstance).map(entry -> (Map<?, ?>) entry).forEach(result::add));
        }
        return result;
    }

    /** Whether the folder of dependencies holds the chart as a folder or as an archive {@code <name>-<version>.tgz}. */
    private static boolean present(final Path charts, final String name) {
        if (Files.isRegularFile(charts.resolve(name).resolve(DESCRIPTOR))) {
            return true;
        }
        if (!Files.isDirectory(charts)) {
            return false;
        }
        try (Stream<Path> files = Files.list(charts)) {
            return files.map(file -> file.getFileName().toString())
                .anyMatch(file -> file.startsWith(name + "-") && file.endsWith(".tgz"));
        } catch (final IOException e) {
            return false;
        }
    }

    private static Optional<Object> read(final Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(MAPPER.readValue(Files.readString(file, StandardCharsets.UTF_8),
                Object.class));
        } catch (final IOException e) {
            // a descriptor Helm cannot read either is reported by Helm when rendering
            return Optional.empty();
        }
    }

    private static void rewrite(final Path file, final Set<String> names) throws IOException {
        final Optional<Object> tree = read(file);
        if (tree.isEmpty() || !(tree.get() instanceof Map<?, ?> map)) {
            return;
        }
        final Map<Object, Object> kept = new LinkedHashMap<>(map);
        final List<?> dependencies = YamlDocuments.list(map, "dependencies");
        if (dependencies.isEmpty()) {
            return;
        }
        kept.put("dependencies", dependencies.stream().filter(entry -> !names.contains(YamlDocuments.text(entry,
            "name"))).toList());
        Files.writeString(file, MAPPER.writeValueAsString(kept), StandardCharsets.UTF_8);
    }
}
