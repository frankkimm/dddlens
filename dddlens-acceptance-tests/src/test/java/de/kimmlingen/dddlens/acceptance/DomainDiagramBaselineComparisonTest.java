package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Compares the domain diagrams dddlens builds itself with those DomainLifeCycles rendered before (kept under
 * {@code golden-baseline-dlc}): no type, no edge and no kind of label may be missing. Additions are listed in the
 * report {@code target/acceptance/baseline-comparison.md}.
 */
@DisplayName("Domain diagrams compared with those of DomainLifeCycles")
class DomainDiagramBaselineComparisonTest {

    private static final Path BASELINE = Path.of("src/test/resources/golden-baseline-dlc");

    @Test
    @DisplayName("loses no type, edge or label of the diagrams of DomainLifeCycles")
    void shouldLoseNothing() throws IOException {
        Examples.run("order-yaml", "baseline-order", false);
        Examples.run("order-adapters", "baseline-order-adapters", false);
        final Path shop = Examples.classes("shop-contexts").getParent().getParent();
        final Path origin = Examples.output("baseline-shop").getParent().resolve("baseline-shop.yaml");
        Files.createDirectories(origin.getParent());
        Files.writeString(origin, Files.readString(shop.resolve("dddlens.yaml"), StandardCharsets.UTF_8)
            .replace("display:\n  origin: layer", "display:\n  origin: all"), StandardCharsets.UTF_8);
        new DddlensRunner().run(new DddlensRequest(origin, List.of(Examples.classes("shop-contexts")),
            Examples.classpath(), Examples.output("baseline-shop"), false));

        final List<String> report = new ArrayList<>(List.of("# Domain diagrams compared with DomainLifeCycles", ""));
        final List<String> missing = new ArrayList<>();
        compare("order/domain", Examples.output("baseline-order").resolve("domain"), report, missing);
        compare("order-adapters/domain", Examples.output("baseline-order-adapters").resolve("domain"), report,
            missing);
        compare("contexts/shop-origin", Examples.output("baseline-shop").resolve("domain"), report, missing);
        Files.write(Examples.output("baseline-comparison.md"), report, StandardCharsets.UTF_8);

        assertThat(missing).as("lost in the domain diagrams").isEmpty();
    }

    private static void compare(final String set, final Path actual, final List<String> report,
            final List<String> missing) throws IOException {
        final List<Path> files;
        try (Stream<Path> stream = Files.list(BASELINE.resolve(set))) {
            files = stream.filter(file -> file.toString().endsWith(".nomnoml")).sorted().toList();
        }
        assertThat(files).as(set).isNotEmpty();
        for (final Path old : files) {
            final Path now = actual.resolve(old.getFileName().toString());
            assertThat(now).as("diagram %s/%s", set, old.getFileName()).exists();
            final BaselineNomnomlReader.Content before = BaselineNomnomlReader.read(old);
            final BaselineNomnomlReader.Content after = BaselineNomnomlReader.read(now);
            final SortedSet<String> lostTypes = difference(before.types(), after.types());
            final SortedSet<String> lostEdges = difference(before.edges(), after.edges());
            lostTypes.forEach(type -> missing.add(set + "/" + old.getFileName() + ": type " + type));
            lostEdges.forEach(edge -> missing.add(set + "/" + old.getFileName() + ": edge " + edge));
            report.add("## " + set + "/" + old.getFileName());
            report.add("");
            report.add("- types before " + before.types().size() + ", after " + after.types().size()
                + "; edges before " + before.edges().size() + ", after " + after.edges().size());
            difference(after.types(), before.types()).forEach(type -> report.add("- added type " + type));
            difference(after.edges(), before.edges()).forEach(edge -> report.add("- added edge " + edge));
            lostTypes.forEach(type -> report.add("- LOST type " + type));
            lostEdges.forEach(edge -> report.add("- LOST edge " + edge));
            report.add("");
        }
    }

    private static SortedSet<String> difference(final SortedSet<String> first, final SortedSet<String> second) {
        final SortedSet<String> result = new TreeSet<>(first);
        result.removeAll(second);
        return result;
    }
}
