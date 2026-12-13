package de.kimmlingen.dddlens.domain.source;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Links into sources")
class SourceLinksTest {

    private static final String C = "abc123";

    @Test
    @DisplayName("turns SSH and HTTP addresses into web addresses and leaves local paths out")
    void shouldFindWebAddress() {
        assertThat(SourceLinks.web("git@github.com:org/repo.git")).contains("https://github.com/org/repo");
        assertThat(SourceLinks.web("ssh://git@git.example.com:7999/scm/shop/deploy.git"))
            .contains("https://git.example.com/scm/shop/deploy");
        assertThat(SourceLinks.web("https://user@gitlab.example.com/a/b/")).contains("https://gitlab.example.com/a/b");
        assertThat(SourceLinks.web("C:/repos/shop")).isEmpty();
        assertThat(SourceLinks.web("../shop")).isEmpty();
        assertThat(SourceLinks.web(null)).isEmpty();
    }

    @Test
    @DisplayName("builds the link of each hosting service with the line")
    void shouldLinkEachHost() {
        assertThat(SourceLinks.hosted("https://github.com/o/r.git", null, C, "charts/a.yaml", 7))
            .contains("https://github.com/o/r/blob/abc123/charts/a.yaml#L7");
        assertThat(SourceLinks.hosted("https://gitlab.com/g/s/r", null, C, "a.yaml", 7))
            .contains("https://gitlab.com/g/s/r/-/blob/abc123/a.yaml#L7");
        assertThat(SourceLinks.hosted("https://bitbucket.org/o/r", null, C, "a.yaml", 7))
            .contains("https://bitbucket.org/o/r/src/abc123/a.yaml#lines-7");
        assertThat(SourceLinks.hosted("https://git.example.com/scm/shop/deploy.git", null, C, "a.yaml", 7))
            .contains("https://git.example.com/projects/SHOP/repos/deploy/browse/a.yaml?at=abc123#7");
        assertThat(SourceLinks.hosted("https://codeberg.org/o/r", null, C, "a.yaml", 0))
            .contains("https://codeberg.org/o/r/src/commit/abc123/a.yaml");
        assertThat(SourceLinks.hosted("https://dev.azure.com/o/p/_git/r", null, C, "a.yaml", 3))
            .contains("https://dev.azure.com/o/p/_git/r?path=/a.yaml&version=GCabc123&line=3&lineEnd=3"
                + "&lineStartColumn=1&lineEndColumn=1");
        assertThat(SourceLinks.hosted("https://git.example.com/shop/deploy.git", SourceLinks.Host.GITEA, C,
            "a.yaml", 2)).contains("https://git.example.com/shop/deploy/src/commit/abc123/a.yaml#L2");
    }

    @Test
    @DisplayName("has no link for unknown services or without commit")
    void shouldHaveNoLinkWithoutServiceOrCommit() {
        assertThat(SourceLinks.hosted("https://github.com/o/r", null, null, "a.yaml", 2)).isEmpty();
        assertThat(SourceLinks.hosted("https://git.example.com/x", null, C, "a.yaml", 1)).isEmpty();
    }
}
