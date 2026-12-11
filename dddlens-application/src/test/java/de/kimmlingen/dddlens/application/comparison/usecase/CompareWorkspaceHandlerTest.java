package de.kimmlingen.dddlens.application.comparison.usecase;

import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff;
import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff.State;
import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.ModelDiffResult;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource.TextSource;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceCommand;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceTextPort;
import de.kimmlingen.dddlens.application.comparison.service.DiffService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.service.DiffFakes;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("CompareWorkspaceHandler")
class CompareWorkspaceHandlerTest {

    private static final String OLD = "1111111111111111111111111111111111111111";
    private static final String NEW = "2222222222222222222222222222222222222222";

    private final Path root = Path.of("repo").toAbsolutePath().normalize();

    private final Path workspaceFile = root.resolve("docs/shop.yaml");

    private final Repository repository = new Repository();

    private final DiffFakes.Files files = new DiffFakes.Files();

    /** Workspace texts are the names of the applications, separated by comma. */
    private final WorkspaceTextPort workspaces = (file, text) -> new Workspace(file, Arrays.stream(text.split(","))
        .map(name -> new Application(name, "1", List.of(new ArtifactCoordinate("com.example", name, null)), null,
            file.getParent().resolve(name + "/dddlens.yaml"), new OutputLocation(file.getParent().resolve("out/" + name),
                false), null, false)).toList(), new SystemSettings(file.getParent().resolve("out/system"), false, "en",
                    false), null, null);

    private final CompareWorkspaceHandler handler = new CompareWorkspaceHandler(repository, workspaces,
        DiffFakes.service(files));

    @Test
    @DisplayName("compares every application and the system overview of two commits")
    void shouldCompareTwoCommits() {
        repository.commit(OLD, "docs/shop.yaml", "order,billing,legacy")
            .commit(OLD, "docs/out/order/model.json", "Order=ENTITY")
            .commit(OLD, "docs/out/billing/model.json", "Bill=ENTITY")
            .commit(OLD, "docs/out/legacy/model.json", "Old=ENTITY")
            .commit(OLD, "docs/out/system/system.json", "system:order,billing")
            .commit(NEW, "docs/shop.yaml", "order,billing,payment")
            .commit(NEW, "docs/out/order/model.json", "Order=AGGREGATE_ROOT")
            .commit(NEW, "docs/out/billing/model.json", "Bill=ENTITY")
            .commit(NEW, "docs/out/system/system.json", "system:order,billing,payment");

        final WorkspaceDiff diff = handler.execute(new CompareWorkspaceCommand(workspaceFile, "main", "feature",
            null, Set.of(DiffCondition.ROLE_CHANGED, DiffCondition.ANY), null));

        assertThat(diff.name()).isEqualTo("shop");
        assertThat(diff.from()).isEqualTo("1111111");
        assertThat(diff.to()).isEqualTo("2222222");
        assertThat(diff.applications()).extracting(ApplicationDiff::name, ApplicationDiff::state).containsExactly(
            tuple("order", State.COMPARED), tuple("billing", State.COMPARED), tuple("payment", State.ADDED),
            tuple("legacy", State.REMOVED));
        assertThat(diff.applications().get(0).changed()).isTrue();
        assertThat(diff.applications().get(1).changed()).isFalse();
        assertThat(diff.system().participants()).singleElement().satisfies(change ->
            assertThat(change.name()).isEqualTo("payment"));
        assertThat(diff.metConditions()).containsEntry(DiffCondition.ROLE_CHANGED, 1)
            .containsEntry(DiffCondition.ANY, 4);
        assertThat(diff.report().content()).isEqualTo("workspace:4:[ROLE_CHANGED, ANY]");
        assertThat(diff.failed()).isTrue();
        assertThat(diff.empty()).isFalse();
        assertThat(repository.resolved).containsExactly("main", "feature");
    }

    @Test
    @DisplayName("takes the working copy from disk if no newer state is given and the older workspace file if missing")
    void shouldCompareWithWorkingCopy() {
        repository.commit(OLD, "docs/out/order/modell.json", "Order=ENTITY");
        files.with(workspaceFile, "order").with(root.resolve("docs/out/order/model.json"), "Order=ENTITY");

        final WorkspaceDiff diff = handler.execute(new CompareWorkspaceCommand(workspaceFile, "main", null, null,
            null, new DiffOutput(root.resolve("diff"), false, "en", 0)));

        assertThat(diff.to()).isEqualTo(WorkspaceDiff.WORKING_COPY);
        assertThat(diff.applications()).singleElement().satisfies(application -> {
            assertThat(application.state()).isEqualTo(State.COMPARED);
            assertThat(application.diff().empty()).isTrue();
        });
        assertThat(diff.system()).isNull();
        assertThat(diff.systemSkippedReason()).isEqualTo(WorkspaceDiff.SKIPPED_MISSING);
        assertThat(diff.writtenFiles()).hasSize(2);
        assertThat(diff.empty()).isTrue();
    }

    @Test
    @DisplayName("names a missing export as not comparable and skips the system overview for a selection")
    void shouldHandleMissingExportsAndSelection() {
        repository.commit(OLD, "docs/shop.yaml", "order,billing,stock")
            .commit(OLD, "docs/out/billing/model.json", "Bill=ENTITY")
            .commit(NEW, "docs/shop.yaml", "order,billing,stock")
            .commit(NEW, "docs/out/order/model.json", "Order=ENTITY");

        final WorkspaceDiff diff = handler.execute(new CompareWorkspaceCommand(workspaceFile, "main", "feature",
            Set.of("order", "billing", "stock"), null, null));

        assertThat(diff.applications()).extracting(ApplicationDiff::reason).containsExactly(
            ApplicationDiff.MISSING_IN_FROM, ApplicationDiff.MISSING_IN_TO, ApplicationDiff.MISSING_IN_BOTH);
        assertThat(diff.systemSkippedReason()).isEqualTo(WorkspaceDiff.SKIPPED_SELECTION);
    }

    @Test
    @DisplayName("names an output directory outside the repository as not comparable")
    void shouldRejectOutputOutsideRepository() {
        final WorkspaceTextPort outside = (file, text) -> new Workspace(file, List.of(new Application("order", "1",
            List.of(new ArtifactCoordinate("com.example", "order", null)), null, file.getParent().resolve("x.yaml"),
            new OutputLocation(root.getParent().resolve("elsewhere"), true), null, false)));
        repository.commit(OLD, "docs/shop.yaml", "order").commit(NEW, "docs/shop.yaml", "order");

        final WorkspaceDiff diff = new CompareWorkspaceHandler(repository, outside, DiffFakes.service(files))
            .execute(new CompareWorkspaceCommand(workspaceFile, "main", "feature", null, null, null));

        assertThat(diff.applications()).singleElement().extracting(ApplicationDiff::reason)
            .isEqualTo(ApplicationDiff.OUTSIDE_REPOSITORY);
    }

    @Test
    @DisplayName("rejects a workspace outside a repository, an unknown state, an unknown application and a missing file")
    void shouldRejectInvalidInput() {
        repository.commit(OLD, "docs/shop.yaml", "order");

        assertThatThrownBy(() -> handler.execute(new CompareWorkspaceCommand(root.resolveSibling("elsewhere/shop.yaml"),
            "main", null, null, null, null)))
            .isInstanceOfSatisfying(DddlensException.class, e -> assertThat(e.code())
                .isEqualTo(DddlensException.INVALID_INPUT)).hasMessageContaining("lies in no repository");
        assertThatThrownBy(() -> handler.execute(command("nonsense", null))).hasMessageContaining("nonsense");
        assertThatThrownBy(() -> handler.execute(new CompareWorkspaceCommand(workspaceFile, "main", "feature",
            Set.of("unknown"), null, null))).hasMessageContaining("Unknown application unknown");
        assertThatThrownBy(() -> handler.execute(new CompareWorkspaceCommand(root.resolve("other.yaml"), "main",
            "feature", null, null, null))).hasMessageContaining("exists in neither state");
        assertThatIllegalArgumentException().isThrownBy(() -> command(" ", null));
        assertThatIllegalArgumentException().isThrownBy(() -> new ApplicationDiff("x", State.COMPARED, null, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new ApplicationDiff("x", State.NOT_COMPARABLE, null,
            null));
        assertThatIllegalArgumentException().isThrownBy(() -> new WorkspaceDiff("w", "a", "b", null, null, null, null,
            null, null, null));
    }

    @Test
    @DisplayName("compares two exports given as text through the use case of exports")
    void shouldCompareModelsThroughUseCase() {
        final CompareModelsHandler models = new CompareModelsHandler(DiffFakes.service(files));

        final ModelDiffResult result = models.execute(new CompareModelsCommand(new TextSource("a", "Order=ENTITY"),
            new TextSource("b", "Order=ENTITY;Voucher=VALUE_OBJECT"), Set.of(DiffCondition.REMOVED_TYPE), null));

        assertThat(result.diff().summary().typesAdded()).isOne();
        assertThat(result.metConditions()).isEmpty();
        assertThat(result.writtenFiles()).isEmpty();
    }

    private CompareWorkspaceCommand command(final String from, final String to) {
        return new CompareWorkspaceCommand(workspaceFile, from, to, null, null, null);
    }

    /**
     * Repository in memory: {@code main} resolves to the old, {@code feature} to the new commit.
     */
    private final class Repository implements WorkspaceRepositoryPort {

        private final Map<String, String> files = new HashMap<>();

        private final List<String> resolved = new ArrayList<>();

        Repository commit(final String commit, final String path, final String content) {
            files.put(commit + ":" + path, content);
            return this;
        }

        @Override
        public Optional<Path> locate(final Path directory) {
            return directory.startsWith(root) ? Optional.of(root) : Optional.empty();
        }

        @Override
        public String resolve(final Path repository, final String ref) {
            resolved.add(ref);
            return switch (ref) {
                case "main" -> OLD;
                case "feature" -> NEW;
                default -> throw DiffService.invalid("Unknown state '" + ref + "'");
            };
        }

        @Override
        public Optional<String> fileAt(final Path repository, final String commit, final String path) {
            return Optional.ofNullable(files.get(commit + ":" + path));
        }
    }
}
