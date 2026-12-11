package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.finding.Severity;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The own architecture of dddlens as a check in the build, without images: every type lies in exactly one area and
 * the areas use each other only in the known places. The images of the self description are made and checked in the
 * showcase; the overview image is checked by {@link SelfOverviewImageAcceptanceTest}.
 */
@DisplayName("Parts of the own architecture")
class SelfPartitionsAcceptanceTest {

    @Test
    @DisplayName("assigns every type to one area, with only the known mutual uses, in strict mode")
    void shouldKeepTheKnownPartsAndDependencies() throws IOException {
        final GenerationResult result = SelfDescription.run(SelfDescription.configuration(),
            new PlaceholderRenderers(), "self-partitions");

        SelfDescription.assertOnlyKnownMutualUses(result.findings());
        final Path output = Examples.output("self-partitions");
        // the diagram texts of the self description, its gallery in src/dddlens/gallery; the images are made on demand
        GoldenFiles.assertMatches(output, SelfDescription.ROOT.resolve("src/dddlens/gallery"), "self",
            Set.of(".nomnoml", ".puml"));
        assertThat(Examples.readWithoutOrigin(output.resolve("domain/overview.nomnoml")))
            .as("with that many areas the overview shows the areas grouped by part")
            .contains("[<AF> Workspace and system <<Part>>|", "ArchitectureModel <<Area>> ]")
            .doesNotContain("<<ValueObject>>");
        assertThat(Examples.readWithoutOrigin(output.resolve("domain/overview-full.nomnoml")))
            .as("the result refers to the domain frame instead of holding the domain types")
            .contains("[<AF> BuildModelResult <<Model>>]  --[<label> model] --> [<AF> ArchitectureModel <<Model>>]")
            .as("nested records of the configuration are application models with part-of edges")
            .contains("[<APM>DddlensConfiguration <<ApplicationModel>>]  +-[<label> rules 0..*] - "
                + "[<APM>RuleConfig <<ApplicationModel>>]")
            .contains("[<DC>BuildModelCommand <<DomainCommand>>]  --[<label> <<is processed by>> "
                + "BuildArchitectureModelHandler.execute] --> "
                + "[<AS>BuildArchitectureModelUseCase <<ApplicationService>>]")
            .contains("[<VO>ArchitectureModel <<ValueObject>>]  +-[<label> types 0..*] - "
                + "[<VO>TypeInfo <<ValueObject>>]")
            .contains("[<VO>Finding <<ValueObject>>]  +-[<label> severity] - [<V>Severity <<Enum>>]")
            .doesNotContain("<<PrimaryAdapter>>", "<<SecondaryAdapter>>");
        assertThat(Examples.readWithoutOrigin(output.resolve("sequences/sequence-BuildArchitectureModel.puml")))
            .contains("[-> P1 : execute(BuildModelCommand)")
            .contains(" : load(Path) [ConfigurationPort]");
    }

    @Test
    @DisplayName("fails on a new mutual use of two areas")
    void shouldFailOnANewMutualUse() {
        final List<Finding> findings = new ArrayList<>();
        for (final String known : SelfDescription.KNOWN_MUTUAL_USES) {
            final String[] areas = known.substring(known.indexOf('[') + 1, known.indexOf(']')).split(", ");
            findings.add(finding(areas[0], areas[1]));
        }
        findings.add(finding("Diagrams", "Workspace"));

        assertThatThrownBy(() -> SelfDescription.assertOnlyKnownMutualUses(findings))
            .isInstanceOf(AssertionError.class).hasMessageContaining("Workspace");
    }

    private static Finding finding(final String first, final String second) {
        return new Finding(FindingCategory.PARTITION_MUTUAL_DEPENDENCY, Severity.INFO, null,
            List.of(first, second));
    }
}
