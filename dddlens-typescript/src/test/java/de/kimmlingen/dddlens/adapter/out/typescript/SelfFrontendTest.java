package de.kimmlingen.dddlens.adapter.out.typescript;

import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendReach;
import de.kimmlingen.dddlens.domain.frontend.Route;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reads the web UI of dddlens itself: its routes, components and the calls of its interface.
 */
@DisplayName("TypeScript on the web UI of dddlens")
class SelfFrontendTest {

    private static final Path WEB_APP = Path.of("../dddlens-ui/src/main/web-app").toAbsolutePath().normalize();

    private static FrontendApplication web;
    private static long millis;

    @BeforeAll
    static void read() {
        final long start = System.nanoTime();
        web = new TypeScriptLanguageExtension().read("dddlens-web", WEB_APP, List.of()).orElseThrow();
        millis = (System.nanoTime() - start) / 1_000_000;
    }

    @Test
    @DisplayName("reads the routes, also those loaded on demand, within 60 seconds")
    void shouldReadRoutes() {
        assertThat(millis).as("reading time").isLessThan(60_000);
        assertThat(web.allRoutes()).extracting(Route::path).contains("", "system", "app/:app/rules",
            "app/:app/files");
        assertThat(web.allRoutes()).filteredOn(route -> "app/:app/files".equals(route.path())).singleElement()
            .satisfies(route -> {
                assertThat(route.lazy()).isTrue();
                assertThat(route.component()).isEqualTo("FilesPage");
            });
    }

    @Test
    @DisplayName("resolves the addresses of the calls of the interface, also through the helper methods")
    void shouldResolveCalls() {
        assertThat(web.calls()).isNotEmpty();
        assertThat(web.calls()).filteredOn(call -> "ApiService".equals(call.owner())).allSatisfy(call ->
            assertThat(call.path()).as(call.member() + " " + call.unresolved()).isNotNull());
        assertThat(web.calls()).anySatisfy(call -> {
            assertThat(call.member()).isEqualTo("configuration");
            assertThat(call.verb()).isEqualTo("GET");
            assertThat(call.path()).isEqualTo("api/query/apps/" + ProjectFactsPlaceholder.VALUE + "/configuration");
        });
        assertThat(web.calls()).extracting(ApiCall::member).doesNotContain("get", "post", "view");
    }

    @Test
    @DisplayName("a route reaches the calls its components make")
    void shouldReachCallsFromRoutes() {
        final Route rules = web.allRoutes().stream().filter(route -> "app/:app/rules".equals(route.path()))
            .findFirst().orElseThrow();

        final FrontendReach.Reached reached = new FrontendReach().reach(web, rules);

        assertThat(reached.components()).contains("ConfigurationPage");
        assertThat(reached.calls()).extracting(ApiCall::member).contains("configuration", "effectiveConfiguration");
    }

    /** The placeholder of unknown parts of an address. */
    private static final class ProjectFactsPlaceholder {
        static final String VALUE = ProjectFacts.PLACEHOLDER;
    }
}
