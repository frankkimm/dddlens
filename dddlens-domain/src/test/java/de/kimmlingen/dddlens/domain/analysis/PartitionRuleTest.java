package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PartitionRule")
class PartitionRuleTest {

    private static final String BASE = "com.example.library";

    private static final PartitionRule RULE = new PartitionRule();

    private static TypeRef type(final String name) {
        return TypeRef.of(BASE + "." + name);
    }

    @Test
    @DisplayName("proposes two packages with layer packages of their own")
    void shouldProposePackagesWithLayers() {
        final PartitionRule.Result result = RULE.propose(BASE, List.of(type("lending.patron.model.Patron"),
            type("lending.patron.application.Holding"), type("catalogue.infrastructure.Database"),
            type("commons.events.Event")));

        assertThat(result.partitions()).containsExactly(
            new PartitionProposal("catalogue", "catalogue..", "own layer packages: infrastructure"),
            new PartitionProposal("lending", "lending..", "own layer packages: application, model"));
        assertThat(result.reason()).isNull();
    }

    @Test
    @DisplayName("proposes nothing for an application cut by aggregates without layers of their own")
    void shouldNotProposeAggregatePackages() {
        final PartitionRule.Result result = RULE.propose(BASE, List.of(type("owner.Owner"),
            type("owner.OwnerRepository"), type("vet.Vet"), type("vet.Vets")));

        assertThat(result.partitions()).isEmpty();
        assertThat(result.reason()).startsWith("fewer than two packages");
    }

    @Test
    @DisplayName("proposes nothing for a single package")
    void shouldNotProposeSinglePackage() {
        final PartitionRule.Result result = RULE.propose(BASE, List.of(type("lending.domain.Book"),
            type("other.Thing"), TypeRef.of("org.other.Outside"), TypeRef.of(BASE + "Sibling")));

        assertThat(result.partitions()).isEmpty();
        assertThat(result.reason()).startsWith("fewer than two packages");
    }

    @Test
    @DisplayName("proposes nothing for an application cut by layers first")
    void shouldNotProposeLayers() {
        final PartitionRule.Result result = RULE.propose(BASE, List.of(type("domain.Book"),
            type("application.Lending"), type("adapter.in.web.Controller"), type("client.model.Payment")));

        assertThat(result.partitions()).isEmpty();
        assertThat(result.reason()).isEqualTo("cut by layers first");
    }

    @Test
    @DisplayName("validates a proposal")
    void shouldValidateProposal() {
        assertThatThrownBy(() -> new PartitionProposal(" ", "a..", "r")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PartitionProposal("a", null, "r")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PartitionProposal("a", "a..", null)).isInstanceOf(NullPointerException.class);
    }
}
