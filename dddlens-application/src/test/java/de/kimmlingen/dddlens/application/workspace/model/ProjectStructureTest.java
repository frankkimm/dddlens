package de.kimmlingen.dddlens.application.workspace.model;

import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Project structure")
class ProjectStructureTest {

    private static final Path ROOT = Path.of("project").toAbsolutePath();

    @Test
    @DisplayName("leaves out an excluded module and every module below an excluded one that collects others")
    void shouldLeaveOutTheModulesBelowAnExcludedOne() {
        final ProjectModule domain = module("shop-domain", ROOT.resolve("shop-domain"), "jar");
        final ProjectModule examples = module("examples", ROOT.resolve("examples"), "pom");
        final ProjectModule example = module("order-example", ROOT.resolve("examples/order-example"), "jar");
        final ProjectModule experiment = module("experiment", ROOT.resolve("experiment"), "jar");
        final ProjectStructure structure = new ProjectStructure(ROOT, List.of(domain, examples, example, experiment),
            null, null);
        final Set<String> excluded = Set.of("examples", "experiment");

        assertThat(structure.excluded(domain, excluded::contains)).isFalse();
        assertThat(structure.excluded(examples, excluded::contains)).isTrue();
        assertThat(structure.excluded(example, excluded::contains)).isTrue();
        assertThat(structure.excluded(experiment, excluded::contains)).isTrue();
    }

    @Test
    @DisplayName("does not take a module for one below another whose folder name only starts the same")
    void shouldNotMistakeASimilarFolderName() {
        final ProjectModule shop = module("shop", ROOT.resolve("shop"), "jar");
        final ProjectModule shopWeb = module("shop-web", ROOT.resolve("shop-web"), "jar");
        final ProjectStructure structure = new ProjectStructure(ROOT, List.of(shop, shopWeb), null, null);

        assertThat(structure.excluded(shopWeb, Set.of("shop")::contains)).isFalse();
    }

    private static ProjectModule module(final String artifact, final Path directory, final String packaging) {
        return new ProjectModule(ArtifactCoordinate.parse("com.example:" + artifact + ":1.0"), directory,
            List.of(directory.resolve("src/main/java")), null, directory.resolve("target/classes"), null, null,
            packaging);
    }
}
