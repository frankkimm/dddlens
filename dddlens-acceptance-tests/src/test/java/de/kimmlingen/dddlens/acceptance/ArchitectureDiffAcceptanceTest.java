package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff;
import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.ModelDiffResult;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.diff.ChangeKind;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.TypeChange;
import de.kimmlingen.dddlens.testsupport.TestFolders;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Compares two states of the architecture end to end: two runs of an example with different configurations, and two
 * commits of a workspace kept in git.
 */
@DisplayName("Architecture diff")
class ArchitectureDiffAcceptanceTest {

    private static final Set<String> OUTPUTS = Set.of(".md", ".json");

    private static final Path RESOURCES = Path.of("src/test/resources/diff");

    private static final String ORDER = "com.example.order.";

    private static Path before;

    private static Path after;

    private final DddlensRunner runner = new DddlensRunner();

    @BeforeAll
    static void runExampleTwice() {
        Examples.run("order-yaml", "diff-before", false);
        Examples.run("order-yaml", "../../dddlens-acceptance-tests/" + RESOURCES.resolve("order-yaml-changed.yaml")
            .toString().replace('\\', '/'), "diff-after", false);
        before = Examples.output("diff-before");
        after = Examples.output("diff-after");
    }

    private ModelDiffResult compare(final DiffOutput output, final DiffCondition... conditions) {
        return runner.compareModels().execute(new CompareModelsCommand(new ModelSource.DirectorySource(before, "main"),
            new ModelSource.DirectorySource(after, "feature"), Set.of(conditions), output));
    }

    @Nested
    @DisplayName("of two exports of an application")
    class Application {

        @Test
        @DisplayName("names exactly the changes made in the configuration")
        void shouldNameExactlyTheChanges() {
            final ModelDiff diff = compare(DiffOutput.inMemory()).diff();

            assertThat(diff.types()).extracting(TypeChange::type, change -> change.kinds().first()).containsExactly(
                tuple(ORDER + "domain.Order", ChangeKind.DETAILS_CHANGED),
                tuple(ORDER + "domain.OrderId", ChangeKind.ROLE_CHANGED),
                tuple(ORDER + "domain.OrderLine", ChangeKind.ROLE_CHANGED),
                tuple(ORDER + "domain.OrderLineId", ChangeKind.ROLE_CHANGED),
                tuple(ORDER + "domain.PricingPolicy", ChangeKind.ROLE_CHANGED));
            assertThat(diff.types()).extracting(change -> change.after().describe()).containsExactly("AGGREGATE_ROOT",
                "VALUE_OBJECT", "VALUE_OBJECT", "VALUE_OBJECT", "–");
            assertThat(diff.findings()).extracting(change -> change.finding().code(), change -> change.finding()
                .type()).containsExactly(tuple("DDDLENS-103", ORDER + "domain.PricingPolicy"),
                    tuple("DDDLENS-105", ORDER + "domain.Order"),
                    tuple("DDDLENS-117", ORDER + "application.OrderService"));
            assertThat(diff.findings()).filteredOn(change -> !"DDDLENS-117".equals(change.finding().code()))
                .allMatch(change -> change.added());
            assertThat(diff.sameApplication()).isTrue();
        }

        @Test
        @DisplayName("finds no change between a state and itself and gives byte-identical results twice")
        void shouldBeEmptyForSameStateAndDeterministic() throws IOException {
            final ModelDiffResult same = runner.compareModels().execute(new CompareModelsCommand(
                new ModelSource.DirectorySource(before, "main"), new ModelSource.FileSource(before.resolve(
                    "model.json"), "main"), null, null));
            assertThat(same.diff().empty()).isTrue();
            assertThat(same.report().content()).contains("No architectural change.");

            compare(new DiffOutput(Examples.output("diff-twice-1"), false, "en", DiffOutput.DEFAULT_MAX_LENGTH));
            compare(new DiffOutput(Examples.output("diff-twice-2"), false, "en", DiffOutput.DEFAULT_MAX_LENGTH));
            GoldenFiles.assertSameContent(Examples.output("diff-twice-1"), Examples.output("diff-twice-2"), OUTPUTS);
        }

        @Test
        @DisplayName("writes report and result as in the golden files, in English and German")
        void shouldMatchGoldenFiles() throws IOException {
            final ModelDiffResult english = compare(new DiffOutput(Examples.output("diff-en"), false, "en",
                DiffOutput.DEFAULT_MAX_LENGTH), DiffCondition.NEW_UNASSIGNED, DiffCondition.REMOVED_TYPE);
            compare(new DiffOutput(Examples.output("diff-de"), false, "de", DiffOutput.DEFAULT_MAX_LENGTH),
                DiffCondition.NEW_UNASSIGNED);

            assertThat(english.metConditions()).containsOnlyKeys(DiffCondition.NEW_UNASSIGNED);
            assertThat(english.writtenFiles()).extracting(file -> file.getFileName().toString())
                .containsExactly("architecture-diff.md", "architecture-diff.json");
            GoldenFiles.assertMatches(Examples.output("diff-en"), "diff/application-en", OUTPUTS);
            GoldenFiles.assertMatches(Examples.output("diff-de"), "diff/application-de", Set.of(".md"));
        }

        @Test
        @DisplayName("shortens a report with many changes and keeps the result complete")
        void shouldShortenLargeReport() throws IOException {
            final Path empty = Examples.output("diff-empty");
            Files.createDirectories(empty);
            Files.writeString(empty.resolve("model.json"), "{\"formatVersion\": 1, \"generator\": {\"dddlens\": \"x\"},"
                + " \"application\": {\"basePackage\": \"com.example.order\"}}\n", StandardCharsets.UTF_8);

            final ModelDiffResult result = runner.compareModels().execute(new CompareModelsCommand(
                new ModelSource.DirectorySource(empty, "empty"), new ModelSource.DirectorySource(before, "main"),
                null, new DiffOutput(Examples.output("diff-large"), false, "en", 800)));

            assertThat(result.report().content().length()).isLessThanOrEqualTo(800);
            assertThat(result.report().content()).containsPattern("… and \\d+ more, see architecture-diff\\.json");
            final JsonNode json = new ObjectMapper().readTree(result.export().content());
            assertThat(json.get("types")).hasSize(result.diff().types().size());
            assertThat(json.at("/summary/typesAdded").asInt()).isEqualTo(result.diff().summary().typesAdded());
        }
    }

    @Nested
    @Tag("integration")
    @DisplayName("of two git states of a workspace")
    class Workspace {

        /**
         * Holds repository and output of the run, so that parallel runs never share a folder; removed by
         * {@link #removeTemp()} because Git writes its objects read-only.
         */
        @TempDir(cleanup = CleanupMode.NEVER)
        private Path temp;

        private Path repository;

        @AfterEach
        void removeTemp() {
            TestFolders.deleteQuietly(temp);
        }

        private Path workspaceFile;

        private void createRepository() throws IOException {
            Assumptions.assumeTrue(git(Path.of("."), "--version").exitCode() == 0, "git is not installed");
            repository = temp.resolve("system-docs");
            Files.createDirectories(repository.resolve("system"));
            workspaceFile = repository.resolve("system/dddlens-workspace.yaml");
            Files.copy(Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
                .resolve("system/dddlens-workspace.yaml"), workspaceFile);
            ok("init", "-q", "-b", "main");
            ok("config", "user.email", "test@example.com");
            ok("config", "user.name", "Test");
            ok("config", "commit.gpgsign", "false");
            put("order-adapters-without-client.json", "system/target/order-adapters/model.json");
            put("payment-model.json", "system/target/payment/model.json");
            put("system-without-client.json", "system/target/system/system.json");
            ok("add", "-A");
            ok("commit", "-q", "-m", "one");
            put("order-adapters-with-client.json", "system/target/order-adapters/model.json");
            put("system-with-client.json", "system/target/system/system.json");
        }

        @Test
        @DisplayName("names the new client of an application and the new connection, between commits and to the "
            + "working copy, without changing the repository")
        void shouldCompareCommitsAndWorkingCopy() throws IOException {
            createRepository();
            final String statusBefore = ok("status", "--porcelain");
            ok("commit", "-q", "-am", "two");
            final String status = ok("status", "--porcelain");
            final String head = ok("rev-parse", "HEAD");

            final WorkspaceDiff commits = runner.compareWorkspace().execute(new CompareWorkspaceCommand(workspaceFile,
                "HEAD~1", "HEAD", null, Set.of(DiffCondition.NEW_SYSTEM_RELATION),
                new DiffOutput(temp.resolve("diff-workspace"), false, "en", DiffOutput.DEFAULT_MAX_LENGTH)));
            ok("reset", "-q", "HEAD~1");
            final WorkspaceDiff workingCopy = runner.compareWorkspace().execute(new CompareWorkspaceCommand(
                workspaceFile, "HEAD", null, null, null, null));

            assertThat(statusBefore).isNotEmpty();
            assertThat(commits.applications()).extracting(ApplicationDiff::name, application ->
                application.diff().empty()).containsExactly(tuple("order-adapters", false), tuple("payment", true));
            assertThat(commits.applications().getFirst().diff().edges()).extracting(change -> change.category()
                .name(), change -> change.subject()).contains(tuple("USED_INTERFACE",
                    "com.example.shop.adapter.out.payment.PaymentRestClient"));
            assertThat(commits.system().addedRelations()).isOne();
            assertThat(commits.metConditions()).containsEntry(DiffCondition.NEW_SYSTEM_RELATION, 1);
            assertThat(workingCopy.to()).isEqualTo(WorkspaceDiff.WORKING_COPY);
            assertThat(workingCopy.applications().getFirst().diff().edges())
                .isEqualTo(commits.applications().getFirst().diff().edges());
            assertThat(ok("status", "--porcelain")).isEqualTo(statusBefore);
            ok("commit", "-q", "-am", "two again");
            assertThat(ok("status", "--porcelain")).isEqualTo(status);
            assertThat(head).isNotBlank();
            final String report = commits.report().content().replace(commits.from(), "FROM").replace(commits.to(),
                "TO");
            Files.writeString(temp.resolve("diff-workspace").resolve(DiffOutput.REPORT_FILE), report,
                StandardCharsets.UTF_8);
            Files.delete(temp.resolve("diff-workspace").resolve(DiffOutput.EXPORT_FILE));
            GoldenFiles.assertMatches(temp.resolve("diff-workspace"), "diff/workspace", Set.of(".md"));
        }

        private void put(final String resource, final String path) throws IOException {
            final Path target = repository.resolve(path);
            Files.createDirectories(target.getParent());
            Files.copy(RESOURCES.resolve(resource), target, StandardCopyOption.REPLACE_EXISTING);
        }

        private String ok(final String... arguments) {
            final Result result = git(repository, arguments);
            assertThat(result.exitCode()).as(String.join(" ", arguments) + ": " + result.output()).isZero();
            return result.output();
        }
    }

    private static Result git(final Path directory, final String... arguments) {
        final List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        try {
            final Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
                .start();
            try (InputStream in = process.getInputStream()) {
                final String output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                return new Result(process.waitFor(), output);
            }
        } catch (final IOException e) {
            return new Result(-1, e.getMessage());
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(-1, e.getMessage());
        }
    }

    private record Result(int exitCode, String output) {
    }
}
