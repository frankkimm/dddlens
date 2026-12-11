package de.kimmlingen.dddlens.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CodeFactsTest {

    @Test
    @DisplayName("Zählt Dateien und Zeilen zusammen und behält die größten Dateien")
    void shouldAddFiguresAndKeepTheLargestFiles() {
        CodeFacts facts = CodeFacts.EMPTY;
        for (int index = 1; index <= 7; index++) {
            facts = facts.plus(CodeFacts.of(new CodeFacts.SourceFile("com.example.T" + index, index * 10L)));
        }

        assertThat(facts.files()).isEqualTo(7);
        assertThat(facts.lines()).isEqualTo(280);
        assertThat(facts.largest()).extracting(CodeFacts.SourceFile::type).containsExactly("com.example.T7",
            "com.example.T6", "com.example.T5", "com.example.T4", "com.example.T3");
    }

    @Test
    @DisplayName("Ordnet gleich große Dateien nach Namen und lehnt negative Werte ab")
    void shouldOrderTiesByNameAndRejectNegativeValues() {
        final CodeFacts facts = new CodeFacts(2, 20, List.of(new CodeFacts.SourceFile("b.B", 10),
            new CodeFacts.SourceFile("a.A", 10)));

        assertThat(facts.largest()).extracting(CodeFacts.SourceFile::type).containsExactly("a.A", "b.B");
        assertThat(new CodeFacts(0, 0, null).largest()).isEmpty();
        assertThatThrownBy(() -> new CodeFacts(-1, 0, List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CodeFacts.SourceFile("a.A", -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Behält die Kennzahlen des Codes in jeder Ableitung des Modells")
    void shouldKeepTheFiguresInTheModel() {
        final CodeFacts facts = CodeFacts.of(new CodeFacts.SourceFile("a.A", 3));
        final ArchitectureModel model = new ArchitectureModel(new java.util.TreeMap<>(), new java.util.TreeMap<>(),
            null, null, null).withCode(facts);

        assertThat(model.withFindings(List.of()).withAdapters(null).withPartitioning(null).withModules(null)
            .withPlacements(null).code()).isEqualTo(facts);
        assertThat(new ArchitectureModel(new java.util.TreeMap<>(), new java.util.TreeMap<>(), null, null, null)
            .code()).isNull();
    }
}
