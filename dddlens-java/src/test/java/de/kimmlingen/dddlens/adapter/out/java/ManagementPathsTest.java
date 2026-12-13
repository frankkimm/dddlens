package de.kimmlingen.dddlens.adapter.out.java;

import de.kimmlingen.dddlens.adapter.out.java.quarkus.QuarkusTechnology;
import de.kimmlingen.dddlens.adapter.out.java.spring.SpringTechnology;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ManagementPathsTest {

    @Test
    @DisplayName("names the paths of the management endpoints of Quarkus, Spring Actuator and springdoc")
    void shouldNameTheManagementPaths() {
        final TechnologyHints.Builder quarkus = TechnologyHints.builder();
        new QuarkusTechnology().hints(quarkus);
        final TechnologyHints.Builder spring = TechnologyHints.builder();
        new SpringTechnology().hints(spring);

        assertThat(quarkus.build().managementPaths()).containsExactly("/q/");
        assertThat(spring.build().managementPaths()).containsExactly("/actuator", "/v3/api-docs", "/swagger-ui");
        assertThat(new JavaLanguageExtension().hints().managementPaths()).contains("/q/", "/actuator");
        assertThat(TechnologyHints.NONE.managementPaths()).isEmpty();
    }
}
