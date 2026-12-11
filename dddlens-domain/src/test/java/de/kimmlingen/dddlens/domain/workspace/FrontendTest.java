package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Frontend")
class FrontendTest {

    @Test
    @DisplayName("is read from its directory, or from the directory within the copy of its repository")
    void shouldFindItsProjectFolder() {
        final Path checkouts = Path.of("work", "checkouts").toAbsolutePath();
        final RepositorySource repository = new RepositorySource("https://example.org/shop-web.git",
            "0123456789abcdef0123456789abcdef01234567", null, false);
        final Frontend local = new Frontend("shop-web", Path.of("work", "shop-web", ".").toAbsolutePath(), List.of(),
            List.of(), List.of(), null);
        final Frontend fetched = new Frontend("shop-web", Path.of("app"), List.of(), List.of(), List.of(),
            repository);

        assertThat(local.project(checkouts)).isEqualTo(Path.of("work", "shop-web").toAbsolutePath());
        assertThat(fetched.project(checkouts))
            .isEqualTo(checkouts.resolve(repository.checkoutPath()).resolve("app").normalize());
    }
}
