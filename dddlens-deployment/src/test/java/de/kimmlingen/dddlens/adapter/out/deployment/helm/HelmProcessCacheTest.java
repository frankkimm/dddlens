package de.kimmlingen.dddlens.adapter.out.deployment.helm;

import de.kimmlingen.dddlens.application.workspace.model.DddlensHome;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Cache of the downloads of Helm")
class HelmProcessCacheTest {

    @Test
    @DisplayName("keeps the downloads in the central folder unless the environment names a cache of Helm")
    void shouldCacheInTheCentralFolder() {
        final Map<String, String> environment = new HashMap<>();
        HelmProcess.cached(environment);
        assertThat(environment).containsEntry("HELM_CACHE_HOME", DddlensHome.current().cache("helm").toString());

        final Map<String, String> own = new HashMap<>(Map.of("HELM_CACHE_HOME", "/own"));
        HelmProcess.cached(own);
        assertThat(own).containsEntry("HELM_CACHE_HOME", "/own");
    }
}
