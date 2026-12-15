package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.system.ApiContract;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Keys of the specifications")
class SpecificationKeysTest {

    private static ApiSpecification specification(final String name, final String version) {
        return new ApiSpecification(name, "specs/" + name + version + ".yaml", List.of(), null, null, null, null,
            version);
    }

    private static ApiContract contract(final String name, final String version) {
        return new ApiContract(specification(name, version), List.of(), List.of(), List.of(), List.of());
    }

    @Test
    @DisplayName("keeps the title where one contract carries it and adds the version where several do")
    void shouldAddTheVersionWhereTitlesRepeat() {
        final SpecificationKeys keys = SpecificationKeys.of(List.of(contract("Orders API", "1.0"),
            contract("Billing API", "1.0"), contract("Billing API", "2.0"), contract("Billing API", "")));

        assertThat(keys.key(contract("Orders API", "1.0"))).isEqualTo("Orders API");
        assertThat(keys.key(specification("Billing API", "1.0"))).isEqualTo("Billing API 1.0");
        assertThat(keys.key(specification("Billing API", "2.0"))).isEqualTo("Billing API 2.0");
        assertThat(keys.key(specification("Billing API", ""))).isEqualTo("Billing API");
        assertThat(SpecificationKeys.of(List.of()).key(specification("Billing API", "2.0"))).isEqualTo("Billing API");
    }
}
