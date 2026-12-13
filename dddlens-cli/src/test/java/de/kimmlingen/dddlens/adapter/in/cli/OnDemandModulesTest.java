package de.kimmlingen.dddlens.adapter.in.cli;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Modules loaded on demand")
class OnDemandModulesTest {

    @Test
    @DisplayName("are not part of the command line, which loads them only when a workspace needs them")
    void shouldNotBundleDeploymentModule() {
        assertThat(getClass().getClassLoader().getResource("META-INF/dddlens/module/dddlens-deployment.properties"))
            .isNull();
        assertThat(getClass().getClassLoader().getResource("META-INF/dddlens/platform-artifacts.properties"))
            .isNull();
    }
}
