package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult.ExcerptLine;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Excerpt of a change of a file")
class CorrectionResultTest {

    private static final String TEXT = "a\nb\nc\nd\ne\nf\ng\nh\ni\nj\nk\nl\n";

    @Test
    @DisplayName("shows an added line with three lines of context before and after")
    void shouldShowAnAddedLine() {
        assertThat(CorrectionResult.excerpt(TEXT, TEXT.replace("f\n", "f\nnew\n"))).containsExactly(
            line(4, "d", "CONTEXT"), line(5, "e", "CONTEXT"), line(6, "f", "CONTEXT"),
            line(7, "new", "ADDED"), line(8, "g", "CONTEXT"), line(9, "h", "CONTEXT"), line(10, "i", "CONTEXT"));
    }

    @Test
    @DisplayName("shows a replaced line removed before added")
    void shouldShowAReplacedLine() {
        assertThat(CorrectionResult.excerpt("a\nb\nc\n", "a\nB\nc\n")).containsExactly(line(1, "a", "CONTEXT"),
            line(2, "b", "REMOVED"), line(2, "B", "ADDED"), line(3, "c", "CONTEXT"));
    }

    @Test
    @DisplayName("shows two distant changes as two places with a gap between them")
    void shouldSeparateDistantChanges() {
        final List<ExcerptLine> excerpt = CorrectionResult.excerpt(TEXT, TEXT.replace("a\n", "A\n")
            .replace("l\n", "L\n"));

        assertThat(excerpt).extracting(ExcerptLine::kind).containsExactly("REMOVED", "ADDED", "CONTEXT", "CONTEXT",
            "CONTEXT", "GAP", "CONTEXT", "CONTEXT", "CONTEXT", "REMOVED", "ADDED");
        assertThat(excerpt).filteredOn(line -> "ADDED".equals(line.kind())).extracting(ExcerptLine::text)
            .containsExactly("A", "L");
    }

    @Test
    @DisplayName("is empty when nothing changed")
    void shouldBeEmptyWithoutChange() {
        assertThat(CorrectionResult.excerpt(TEXT, TEXT)).isEmpty();
        assertThat(new CorrectionResult("f", "x", null, null, null, false).excerpt()).isEmpty();
    }

    private static ExcerptLine line(final int number, final String text, final String kind) {
        return new ExcerptLine(number, text, kind);
    }
}
