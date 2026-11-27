package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Both writers show the same diagram: every box under its name, every edge once and every legend entry. Checked
 * against the model, without reading the written texts back as diagrams.
 */
class WriterConsistencyTest {

    static Stream<ClassDiagram> diagrams() {
        return Stream.of(Pictures.domain(false, LegendLayout.HORIZONTAL), Pictures.domain(true,
            LegendLayout.VERTICAL), Pictures.adapter());
    }

    @ParameterizedTest
    @MethodSource("diagrams")
    void shouldShowTheSameBoxesEdgesAndLegendInBothFormats(final ClassDiagram diagram) {
        final String nomnoml = new NomnomlWriter().write(diagram);
        final String plantUml = new PlantUmlWriter().write(diagram);
        final long edges = diagram.items().stream().filter(Edge.class::isInstance).count()
            + diagram.items().stream().filter(Frame.class::isInstance)
                .flatMap(frame -> ((Frame) frame).items().stream()).filter(Edge.class::isInstance).count();

        for (final Box box : diagram.boxes()) {
            final String name = NomnomlWriter.markedName(box);
            assertThat(nomnoml).contains("> " + name + " <<" + box.stereotype() + ">>");
            assertThat(plantUml).contains("class \"" + name + "\"");
        }
        assertThat(lines(nomnoml).stream().filter(line -> line.contains("]  ")).count()).isEqualTo(edges);
        assertThat(lines(plantUml).stream().filter(line -> line.matches("\\s*C_\\w+ \\S+ \\w+.*")
            && !line.contains("[hidden]")).count()).isEqualTo(edges);
        for (final Legend.Role role : diagram.legend().roles()) {
            assertThat(nomnoml).contains("[<" + role.style() + "> " + role.stereotype() + "]");
            assertThat(plantUml).contains("> " + role.stereotype() + " |");
        }
        diagram.legend().writtenSections().forEach(section -> section.entries().forEach(entry -> {
            assertThat(nomnoml).contains(entry);
            assertThat(plantUml).contains(entry);
        }));
    }

    private static List<String> lines(final String text) {
        return text.lines().toList();
    }
}
