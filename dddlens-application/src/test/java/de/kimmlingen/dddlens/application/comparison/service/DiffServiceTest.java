package de.kimmlingen.dddlens.application.comparison.service;

import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.ModelDiffResult;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource.DirectorySource;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource.FileSource;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource.TextSource;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.service.DiffFakes;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("DiffService")
class DiffServiceTest {

    private final DiffFakes.Files files = new DiffFakes.Files();

    private final DiffService service = DiffFakes.service(files);

    @Test
    @DisplayName("reads an export from a file, from an output directory and from text, with the labels of the states")
    void shouldReadFromEverySource() {
        files.with(Path.of("before/model.json"), "Order=ENTITY").with(Path.of("legacy/modell.json"), "Order=ENTITY")
            .with(Path.of("export.json"), "Order=ENTITY");

        final ExportedModel file = service.read(new FileSource(Path.of("export.json")));
        final ExportedModel directory = service.read(new DirectorySource(Path.of("before"), "main"));
        final ExportedModel legacy = service.read(new DirectorySource(Path.of("legacy")));
        final ExportedModel text = service.read(new TextSource("a1b2c3d", "Order=ENTITY"));

        assertThat(file.label()).isEqualTo("export.json");
        assertThat(directory.label()).isEqualTo("main");
        assertThat(legacy.label()).isEqualTo("legacy");
        assertThat(text.label()).isEqualTo("a1b2c3d");
        assertThat(List.of(file, directory, legacy, text)).allSatisfy(model ->
            assertThat(model.types()).hasSize(1));
    }

    @Test
    @DisplayName("rejects a missing file and a directory without export as invalid input")
    void shouldRejectMissingExports() {
        assertThatThrownBy(() -> service.read(new FileSource(Path.of("missing.json"))))
            .isInstanceOfSatisfying(DddlensException.class, e -> assertThat(e.code())
                .isEqualTo(DddlensException.INVALID_INPUT)).hasMessageContaining("missing.json");
        assertThatThrownBy(() -> service.read(new DirectorySource(Path.of("empty"))))
            .hasMessageContaining("model.json or modell.json").hasMessageContaining("empty");
        assertThatIllegalArgumentException().isThrownBy(() -> new TextSource(" ", "{}"));
    }

    @Test
    @DisplayName("compares, checks the conditions and writes report and result into the directory")
    void shouldFinishAndWriteFiles() {
        final ModelDiff diff = service.compare(service.read(new TextSource("a", "Order=ENTITY;Draft=ENTITY")),
            service.read(new TextSource("b", "Order=AGGREGATE_ROOT")));
        final Path directory = Path.of("out");

        final ModelDiffResult result = service.finish(diff, Set.of(DiffCondition.ROLE_CHANGED,
            DiffCondition.NEW_FINDINGS, DiffCondition.REMOVED_TYPE), new DiffOutput(directory, false, "de", 0));

        assertThat(result.metConditions()).containsExactly(Map.entry(DiffCondition.ROLE_CHANGED, 1),
            Map.entry(DiffCondition.REMOVED_TYPE, 1));
        assertThat(result.failed()).isTrue();
        assertThat(result.report().content()).isEqualTo("de:2:[ROLE_CHANGED, REMOVED_TYPE]");
        assertThat(result.writtenFiles()).containsExactly(directory.resolve("architecture-diff.md"),
            directory.resolve("architecture-diff.json"));
        assertThat(files.written()).containsEntry(directory.resolve("architecture-diff.json"), "{2}");
    }

    @Test
    @DisplayName("writes no files for the standard output or without directory")
    void shouldNotWriteForStandardOutput() {
        final ModelDiff diff = service.compare(service.read(new TextSource("a", "")), service.read(new TextSource(
            "b", "")));

        final ModelDiffResult toStandardOutput = service.finish(diff, Set.of(DiffCondition.ANY),
            new DiffOutput(Path.of("out"), true, "en", 10));
        final ModelDiffResult inMemory = service.finish(diff, Set.of(), DiffOutput.inMemory());

        assertThat(toStandardOutput.writtenFiles()).isEmpty();
        assertThat(toStandardOutput.failed()).isFalse();
        assertThat(inMemory.writtenFiles()).isEmpty();
        assertThat(files.written()).isEmpty();
        assertThat(service.metConditions(Set.of(DiffCondition.ANY), List.of(diff), null, 2))
            .containsEntry(DiffCondition.ANY, 2);
        assertThatIllegalArgumentException().isThrownBy(() -> new DiffOutput(null, false, "en", -1));
        assertThat(new DiffOutput(null, false, "fr", 0).language()).isEqualTo("en");
    }
}
