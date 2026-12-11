package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Applications without a domain layer get one domain picture from the role model instead of domain diagrams.
 */
@DisplayName("Application without domain layer")
class ApplicationOnlyAcceptanceTest {

    @Test
    @DisplayName("renders the domain picture without findings, weaving or DomainLifeCycles")
    void shouldRenderDomainPicture() throws IOException {
        final GenerationResult result = Examples.run("order-application-only", "application-only", true);

        // The use case has no inbound adapter here: only this hint.
        assertThat(result.findings()).extracting(finding -> finding.category())
            .containsExactly(FindingCategory.USE_CASE_CHAIN_OPEN);
        final Path output = Examples.output("application-only");
        assertThat(output.resolve("enhanced-classes")).doesNotExist();
        assertThat(Examples.readWithoutOrigin(output.resolve("domain/overview.nomnoml")))
            .as("the application model forms a frame without members, the read model stands outside")
            .contains("[<AF> ImportResult <<Model>>|\n// !!! com.example.orderimport.application.model.ImportResult "
                + "!!!\n[<APM> ImportResult <<ApplicationModel>> ]")
            .contains("[<AF> ImportResult <<Model>>]  --[<label> imported] --> [<RM>OrderOverview <<ReadModel>>]")
            .doesNotContain("[<AF> OrderOverview <<Model>>")
            .as("interface and its only implementation are one box named after the interface")
            .contains("[<DC>ImportOrdersCommand <<DomainCommand>>]  --[<label> <<is processed by>> "
                + "ImportOrdersHandler.execute] --> [<AS>ImportOrdersUseCase <<ApplicationService>>]")
            .contains("[<AS>ImportOrdersUseCase <<ApplicationService>>]  --[<label> <<provides>> "
                + "ImportOrdersHandler.execute] --> [<AF> ImportResult <<Model>>]")
            .contains("[<SP>OrderSourcePort <<SecondaryPort>>]  --[<label> <<provides>> OrderSourcePort.fetch] --> "
                + "[<RM>OrderOverview <<ReadModel>>]")
            .contains("[<AS>ImportOrdersUseCase <<ApplicationService>>]  -> [<SP>CatalogPort <<SecondaryPort>>]")
            .doesNotContain("ImportOrdersHandler <<", "<<PrimaryAdapter>>", "<<SecondaryAdapter>>");
        assertThat(Examples.readWithoutOrigin(output.resolve("sequences/sequence-ImportOrders.puml")))
            .as("sequences come from the model, without weaving")
            .contains("participant \"OrderSourceClient\" as P2 <<Adapter>>")
            .contains("P1 -> P2 : fetch(String, String) [OrderSourcePort]");
        GoldenFiles.assertMatches(output, "order-application-only", Set.of(".nomnoml", ".puml"));
    }

    @Test
    @DisplayName("draws sequences for reading use cases only with allUseCases")
    void shouldDrawReadingUseCasesOnlyWhenSwitchedOn() throws IOException {
        Examples.run("order-application-only", "dddlens-query-off.yaml", "application-query-off", true);
        Examples.run("order-application-only", "dddlens-query.yaml", "application-query", true);

        assertThat(Examples.output("application-query-off").resolve("sequences")).doesNotExist();
        assertThat(Examples.readWithoutOrigin(Examples.output("application-query")
            .resolve("sequences/sequence-ImportOrders.puml")))
            .contains("P1 -> P2 : fetch(String, String) [OrderSourcePort]");
    }

    @Test
    @DisplayName("an application without any role yields a hint and no diagram")
    void shouldHintWithoutRoles() throws IOException {
        final GenerationResult result = Examples.run("order-application-only", "dddlens-empty.yaml",
            "application-empty", false);

        assertThat(result.successful()).isTrue();
        assertThat(result.findings()).extracting(Finding::category).contains(FindingCategory.NO_ROLES_AT_ALL);
        assertThat(Examples.output("application-empty").resolve("domain")).doesNotExist();
        assertThat(result.report()).exists();
    }
}
