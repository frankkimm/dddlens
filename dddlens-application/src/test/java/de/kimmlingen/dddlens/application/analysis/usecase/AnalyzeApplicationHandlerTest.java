package de.kimmlingen.dddlens.application.analysis.usecase;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationCommand;
import de.kimmlingen.dddlens.application.analysis.service.AnalysisService;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.analysis.AnalysisStatus;
import de.kimmlingen.dddlens.domain.analysis.ComparedRoles;
import de.kimmlingen.dddlens.domain.analysis.ComparisonResult;
import de.kimmlingen.dddlens.domain.analysis.ConfigurationProposal;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.RoleDeviation;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AnalyzeApplicationHandler")
class AnalyzeApplicationHandlerTest {

    @Test
    @DisplayName("summarises the analysis of the shared flow")
    void shouldSummariseAnalysis() {
        final TypeRef open = TypeRef.of("com.example.domain.Open");
        final ConfigurationProposal proposal = new ConfigurationProposal("com.example", "hexagonal", false,
            List.of(new ProfileAssessment("hexagonal", 0.8, null)), new StructureProposal(List.of("domain.."), null,
                false, null), null, null, new TreeSet<>(List.of(open)), 1, 10, null, AnalysisStatus.PARTIAL);
        final ComparisonResult comparison = new ComparisonResult(10, 9, List.of(new RoleDeviation(open,
            ComparedRoles.of(List.of(Role.ENTITY), "classes"), ComparedRoles.none())), null);
        final AnalysisService.Analysis analysis = new AnalysisService.Analysis(new AnalysisOutcome(proposal,
            comparison, null, null, "dddlens.proposed.yaml", true, null, null), null, Path.of("p.yaml"),
            Path.of("report.md"), Path.of("analysis.json"));

        final AnalysisResult result = AnalyzeApplicationHandler.result(analysis);

        assertThat(result.partial()).isTrue();
        assertThat(result.selectedProfile()).isEqualTo("hexagonal");
        assertThat(result.score()).isEqualTo(0.8);
        assertThat(result.agreement()).isEqualTo(0.9);
        assertThat(result.deviations()).isOne();
        assertThat(result.typesInScope()).isEqualTo(10);
        assertThat(result.typesWithRole()).isEqualTo(9);
        assertThat(result.openTypes()).isOne();
        assertThat(result.proposalFile()).isEqualTo(Path.of("p.yaml"));
        assertThat(result.report()).isEqualTo(Path.of("report.md"));
    }

    @Test
    @DisplayName("passes input, files and options to the shared flow")
    void shouldPassCommandToService() {
        final AnalyzeApplicationCommand command = new AnalyzeApplicationCommand(new AnalysisInput(null, null),
            Path.of("dddlens.yaml"), Path.of("analysis"), null);

        assertThat(command.options()).isEqualTo(AnalysisOptions.DEFAULT);
        assertThat(new AnalysisOptions(" ", "", "DE")).isEqualTo(new AnalysisOptions(null, null, "de"));
        assertThat(AnalysisOptions.DEFAULT.withBasePackage("com.example").basePackage()).isEqualTo("com.example");
    }
}
