package de.kimmlingen.dddlens.application.model;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BasisKind;
import de.kimmlingen.dddlens.application.rolemodel.model.InputBasis;
import de.kimmlingen.dddlens.application.rolemodel.model.LombokUse;
import de.kimmlingen.dddlens.application.rolemodel.model.RepositoryOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.SkippedFile;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceReport;
import de.kimmlingen.dddlens.application.workspace.model.CheckedOutRepository;
import de.kimmlingen.dddlens.application.workspace.model.CompiledSources;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import de.kimmlingen.dddlens.application.workspace.model.ProjectStructure;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Models of projects and sources")
class SourceModelsTest {

    private static final String HASH = "500158f732419217507c7656904b8e6aa1bcc0d6";

    @TempDir
    private Path work;

    @Test
    @DisplayName("knows whether a module is analysable and whether a build left classes")
    void shouldDescribeModule() throws IOException {
        final ProjectModule module = module("shop-domain", "jar", List.of(work.resolve("src/main/java")));
        final ProjectModule parent = module("shop", "pom", List.of(work.resolve("src/main/java")));
        final ProjectModule empty = module("shop-docs", " ", List.of());

        assertThat(module.analysable()).isTrue();
        assertThat(parent.analysable()).isFalse();
        assertThat(empty.analysable()).isFalse();
        assertThat(empty.packaging()).isEqualTo("jar");
        assertThat(module.encoding()).isEqualTo("UTF-8");
        assertThat(module.release()).isNull();
        assertThat(module.hasClasses()).isFalse();

        Files.createDirectories(work.resolve("target/classes/demo"));
        assertThat(module.hasClasses()).isFalse();
        Files.writeString(work.resolve("target/classes/demo/A.class"), "");
        assertThat(module.hasClasses()).isTrue();
    }

    @Test
    @DisplayName("finds modules by group and artifact and lists the analysable ones")
    void shouldFindModules() {
        final ProjectModule domain = module("shop-domain", "jar", List.of(work));
        final ProjectModule parent = module("shop", "pom", List.of());
        final ProjectStructure structure = new ProjectStructure(work, List.of(parent, domain), null, null);

        assertThat(structure.module(ArtifactCoordinate.parse("com.example:shop-domain:9"))).contains(domain);
        assertThat(structure.module(ArtifactCoordinate.parse("com.example:other"))).isEmpty();
        assertThat(structure.analysableModules()).containsExactly(domain);
        assertThat(structure.classpath()).isEmpty();
        assertThat(structure.unresolved()).isEmpty();
    }

    @Test
    @DisplayName("sorts the findings of compiling and defaults Lombok to absent")
    void shouldSortSourceReport() {
        final SourceReport report = new SourceReport(3,
            List.of(new SkippedFile("b\\B.kt", SkippedFile.Reason.OTHER_LANGUAGE),
                new SkippedFile("a/A.java", SkippedFile.Reason.SYNTAX_ERROR)),
            new TreeMap<>(Map.<String, SortedSet<String>>of("OrdersApi", new TreeSet<>(Set.of("z.Web", "a.Web")))),
            new TreeSet<>(Set.of("x.B#run", "x.A#run")), List.of("g:z:1", "g:a:1"), null);

        assertThat(report.skippedFiles()).extracting(SkippedFile::path).containsExactly("a/A.java", "b/B.kt");
        assertThat(report.missingTypes().get("OrdersApi")).containsExactly("a.Web", "z.Web");
        assertThat(report.uncompilableMethods()).containsExactly("x.A#run", "x.B#run");
        assertThat(report.unresolvedDependencies()).containsExactly("g:a:1", "g:z:1");
        assertThat(report.lombok()).isEqualTo(LombokUse.NONE);
        assertThat(SkippedFile.Reason.OTHER_LANGUAGE.fileName()).isEqualTo("other-language");
        assertThatThrownBy(() -> new SourceReport(-1, null, null, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SkippedFile(" ", SkippedFile.Reason.SYNTAX_ERROR))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("needs the Lombok version whenever Lombok is on the class path")
    void shouldRequireLombokVersion() {
        assertThat(new LombokUse(LombokUse.Mode.AGENT, " 1.18.48 ").version()).isEqualTo("1.18.48");
        assertThat(new LombokUse(LombokUse.Mode.NONE, "1.18.48").version()).isNull();
        assertThat(LombokUse.Mode.DELOMBOK.fileName()).isEqualTo("delombok");
        assertThatThrownBy(() -> new LombokUse(LombokUse.Mode.UNAVAILABLE, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("names only the new bases and fetched repositories in the outputs")
    void shouldNameBasis() {
        final SourceReport report = new SourceReport(0, null, null, null, null, null);
        final CheckedOutRepository repository = new CheckedOutRepository(
            new RepositorySource("https://host/a/b", HASH, null), work, " " + HASH + " ", true);

        assertThat(InputBasis.REPOSITORY.named()).isFalse();
        assertThat(InputBasis.BUILD.named()).isFalse();
        assertThat(new InputBasis(BasisKind.CLASSES_PROJECT, " ", null, null).named()).isTrue();
        assertThat(new InputBasis(BasisKind.CLASSES_PROJECT, " ", null, null).reason()).isNull();
        assertThat(new InputBasis(BasisKind.SOURCES, "no classes", report, null).named()).isTrue();
        assertThat(new InputBasis(BasisKind.CLASSES_REPOSITORY, null, null,
            new RepositoryOrigin("https://host/a/b", HASH, HASH))
            .named()).isTrue();
        assertThatThrownBy(() -> new RepositoryOrigin(" ", HASH, HASH)).isInstanceOf(IllegalArgumentException.class);
        assertThat(repository.commit()).isEqualTo(HASH);
        assertThat(BasisKind.CLASSES_PROJECT.fileName()).isEqualTo("classes-project");
        assertThatThrownBy(() -> new InputBasis(BasisKind.SOURCES, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new InputBasis(BasisKind.CLASSES_PROJECT, null, report, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CheckedOutRepository(repository.source(), work, " ", false))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("keeps the basis when the application is named and replaces it on request")
    void shouldCarryBasis() {
        final AnalysisInput input = new AnalysisInput(List.of(work), List.of());
        final InputBasis sources = new InputBasis(BasisKind.SOURCES, "no classes",
            new SourceReport(1, null, null, null, null, null), null);

        assertThat(input.basis()).isEqualTo(InputBasis.REPOSITORY);
        final AnalysisInput named = input.withBasis(sources).withApplication("shop", "1");
        assertThat(named.basis()).isEqualTo(sources);
        assertThat(named.provenance().applicationName()).isEqualTo("shop");
        assertThat(new CompiledSources(null, sources.sources()).classDirectories()).isEmpty();
    }

    private ProjectModule module(final String artifact, final String packaging, final List<Path> sources) {
        return new ProjectModule(ArtifactCoordinate.parse("com.example:" + artifact + ":1.0"), work, sources,
            null, work.resolve("target/classes"), " ", null, packaging);
    }
}
