package de.kimmlingen.dddlens.domain.frontend;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FrontendDetection")
class FrontendDetectionTest {

    private final FrontendDetection detection = new FrontendDetection();

    @Test
    @DisplayName("takes the descriptions of interfaces from the generators of clients in the scripts")
    void shouldFindTheDescriptionsInTheScripts() {
        assertThat(FrontendDetection.descriptions("openapi-typescript ../openapi/ui-api.yaml -o src/api/schema.d.ts"))
            .containsExactly("../openapi/ui-api.yaml");
        assertThat(FrontendDetection.descriptions("npm run clean && npx openapi-generator-cli generate "
            + "-g typescript-angular -i specs/core.json -o src/generated")).containsExactly("specs/core.json");
        assertThat(FrontendDetection.descriptions("ng build --configuration production")).isEmpty();
    }

    @Test
    @DisplayName("gives each prefix of the proxy to the only application with the port of its target")
    void shouldAssignThePrefixesByPort() {
        final FrontendDetection.Proposal proposal = detection.propose(new FrontendDetection.Folder("angular",
            Map.of("generate", "openapi-typescript api/orders.yaml -o x.d.ts"), List.of(
                new FrontendDetection.ProxyEntry("/api/orders", "http://localhost:8081", ""),
                new FrontendDetection.ProxyEntry("/api/payments", "http://localhost:8080", null),
                new FrontendDetection.ProxyEntry("/api/other", "http://localhost:9999", null))),
            Map.of("orders", 8081, "payments", 8080, "billing", 8080));

        assertThat(proposal.apis()).containsExactly("api/orders.yaml");
        assertThat(proposal.prefixes()).extracting(FrontendDetection.PrefixProposal::prefix,
            FrontendDetection.PrefixProposal::application).containsExactly(
                org.assertj.core.groups.Tuple.tuple("/api/orders", "orders"),
                org.assertj.core.groups.Tuple.tuple("/api/payments", null),
                org.assertj.core.groups.Tuple.tuple("/api/other", null));
        assertThat(proposal.prefixes().getFirst().rewrite()).isEmpty();
    }

    @Test
    @DisplayName("proposes nothing for a project that is no frontend")
    void shouldProposeNothingWithoutFramework() {
        assertThat(detection.propose(new FrontendDetection.Folder(null, Map.of(), List.of()), Map.of())).isNull();
    }
}
