package de.kimmlingen.dddlens.domain.diagram;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DiagramFamilyTest {

    @ParameterizedTest(name = "{0} belongs to {1}")
    @CsvSource({
        "DOMAIN_OVERVIEW, DOMAIN", "DOMAIN_AGGREGATE, DOMAIN", "DOMAIN_TOPIC, DOMAIN", "DOMAIN_MODEL, DOMAIN",
        "ADAPTER_IN_OVERVIEW, ADAPTERS", "ADAPTER_IN_DETAIL, ADAPTERS", "ADAPTER_OUT_OVERVIEW, ADAPTERS",
        "ADAPTER_OUT_DETAIL, ADAPTERS", "SEQUENCE, SEQUENCES", "USE_CASE, USE_CASES"
    })
    void shouldMapEveryKindToItsFamily(final DiagramKind kind, final DiagramFamily family) {
        assertThat(DiagramFamily.of(kind)).isEqualTo(family);
    }

    @Test
    void shouldReadFamiliesByTheirNameInTheConfiguration() {
        assertThat(DiagramFamily.ofFileName("Adapters")).isEqualTo(DiagramFamily.ADAPTERS);
        assertThat(DiagramFamily.SEQUENCES.fileName()).isEqualTo("sequences");
        assertThat(DiagramFamily.fileNames()).containsExactly("domain", "adapters", "sequences", "useCases",
            "modules");
        assertThat(DiagramFamily.ofFileName("usecases")).isEqualTo(DiagramFamily.USE_CASES);
        assertThatThrownBy(() -> DiagramFamily.ofFileName("system"))
            .hasMessage("unknown value 'system'; expected one of domain, adapters, sequences, useCases, modules");
    }

    @Test
    void shouldKnowWhichOptionsApplyToWhichFamily() {
        assertThat(DisplayOption.LAYOUT.appliesTo(DiagramFamily.DOMAIN)).isTrue();
        assertThat(DisplayOption.LAYOUT.appliesTo(DiagramFamily.ADAPTERS)).isFalse();
        assertThat(DisplayOption.FIELDS.families()).containsExactly(DiagramFamily.DOMAIN, DiagramFamily.ADAPTERS);
        assertThat(DisplayOption.LEGEND.families()).containsExactly(DiagramFamily.values());
        assertThat(DisplayOption.keys())
            .containsExactly("legend", "legendLayout", "fields", "methods", "layout", "origin", "versions");
    }
}
