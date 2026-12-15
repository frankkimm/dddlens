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

    @Test
    @DisplayName("splits the web address of a file into repository, ref and path")
    void shouldParseTheWebAddressOfAFile() {
        assertThat(SourceLinks.parse("https://github.com/example/catalog/blob/main/apis/orders.yaml#L3"))
            .contains(new SourceLinks.WebLocation("https://github.com/example/catalog", "main", "apis/orders.yaml"));
        assertThat(SourceLinks.parse("https://gitlab.example.com/shop/platform/catalog/-/blob/v1.2/apis.yaml"))
            .contains(new SourceLinks.WebLocation("https://gitlab.example.com/shop/platform/catalog", "v1.2",
                "apis.yaml"));
        assertThat(SourceLinks.parse(
            "https://git.example.com/projects/SHOP/repos/catalog/browse/apis/all.yaml?at=refs%2Fheads%2Frelease"))
            .contains(new SourceLinks.WebLocation("https://git.example.com/scm/shop/catalog.git", "release",
                "apis/all.yaml"));
        assertThat(SourceLinks.parse("https://git.example.com/projects/SHOP/repos/catalog/browse/apis/all.yaml"))
            .contains(new SourceLinks.WebLocation("https://git.example.com/scm/shop/catalog.git", null,
                "apis/all.yaml"));
    }

    @Test
    @DisplayName("keeps the scheme of the address and decodes the path")
    void shouldKeepTheSchemeAndDecodeThePath() {
        assertThat(SourceLinks.parse("http://git.example.com/projects/SHOP/repos/catalog/browse/my%20apis/a+b.yaml"))
            .contains(new SourceLinks.WebLocation("http://git.example.com/scm/shop/catalog.git", null,
                "my apis/a+b.yaml"));
        assertThat(SourceLinks.parse("http://github.example.com/example/catalog/blob/main/apis.yaml"))
            .contains(new SourceLinks.WebLocation("http://github.example.com/example/catalog", "main", "apis.yaml"));
    }

    @Test
    @DisplayName("has no parts for addresses that name no file of a known form")
    void shouldNotParseOtherAddresses() {
        assertThat(SourceLinks.parse("https://github.com/example/catalog")).isEmpty();
        assertThat(SourceLinks.parse("https://wiki.example.com/pages/catalog.yaml")).isEmpty();
        assertThat(SourceLinks.parse(null)).isEmpty();
    }
}
