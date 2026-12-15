package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Repository source")
class RepositorySourceTest {

    static final String HASH = "500158f732419217507c7656904b8e6aa1bcc0d6";

    @ParameterizedTest
    @CsvSource({
        "https://github.com/acme/shop, github.com/acme/shop",
        "https://github.com/acme/shop.git, github.com/acme/shop",
        "https://user@git.example.org:8443/team/sub/shop.git, git.example.org/team/sub/shop",
        "ssh://git@github.com/acme/shop.git, github.com/acme/shop",
        "git@github.com:acme/shop.git, github.com/acme/shop"})
    @DisplayName("places the copy below host and path of the address")
    void shouldDeriveCheckoutPath(final String url, final String path) {
        assertThat(new RepositorySource(url, HASH, null).checkoutPath()).isEqualTo(Path.of(path));
    }

    @ParameterizedTest
    @ValueSource(strings = {"file:///C:/repos/shop", "file:///srv/repos/shop.git", "C:\\repos\\shop"})
    @DisplayName("places the copy of a local repository below local with its last folder and a short hash")
    void shouldShortenLocalCheckoutPath(final String url) {
        final Path path = new RepositorySource(url, HASH, null).checkoutPath();

        assertThat(path.getNameCount()).isEqualTo(2);
        assertThat(path.getName(0)).isEqualTo(Path.of("local"));
        assertThat(path.getName(1).toString()).matches("shop-[0-9a-f]{1,6}");
    }

    @Test
    @DisplayName("reads a local path relative to the workspace file and keeps other addresses")
    void shouldResolveARelativeLocalPath(@org.junit.jupiter.api.io.TempDir final Path base) {
        assertThat(RepositorySource.resolved("../shop", base.resolve("workspace")))
            .isEqualTo(base.resolve("shop").toUri().toString()).startsWith("file:");
        assertThat(RepositorySource.resolved("https://git.example.com/shop.git", base))
            .isEqualTo("https://git.example.com/shop.git");
        assertThat(RepositorySource.resolved("git@git.example.com:shop/order.git", base))
            .isEqualTo("git@git.example.com:shop/order.git");
        assertThat(RepositorySource.resolved("/srv/git/shop", base)).isEqualTo("/srv/git/shop");
        assertThat(RepositorySource.resolved("C:/git/shop", base)).isEqualTo("C:/git/shop");
        assertThat(RepositorySource.resolved(null, base)).isNull();
    }

    @Test
    @DisplayName("keeps the copy of a deeply nested local repository short and apart from others with the same name")
    void shouldKeepDeepLocalCheckoutPathShort() {
        final String deep = "file:///C:/Users/someone/AppData/Local/Temp/tmp.4k9SdXNYxV/public/module/target/acceptance/"
            + "repository/sources/shop";
        final Path path = new RepositorySource(deep, HASH, null).checkoutPath();

        assertThat(path.toString().length()).isLessThan(30);
        assertThat(path).isNotEqualTo(new RepositorySource("file:///C:/other/shop", HASH, null).checkoutPath());
    }

    @Test
    @DisplayName("keeps no step out of the folder for fetched repositories")
    void shouldDropParentSegments() {
        assertThat(new RepositorySource("https://host/../../acme/shop", HASH, null).checkoutPath())
            .isEqualTo(Path.of("host/acme/shop"));
    }

    @Test
    @DisplayName("names the requested state as commit or tag and lowers the hash")
    void shouldNameRequestedState() {
        assertThat(new RepositorySource(" https://host/a/b ", HASH.toUpperCase(), " ").requested()).isEqualTo(HASH);
        assertThat(new RepositorySource("https://host/a/b", null, "v1.0").requested()).isEqualTo("tags/v1.0");
        assertThat(new RepositorySource("https://host/a/b", null, "v1.0").url()).isEqualTo("https://host/a/b");
    }

    @Test
    @DisplayName("needs exactly one of commit and tag")
    void shouldRequireExactlyOneState() {
        assertThatThrownBy(() -> new RepositorySource("https://host/a/b", null, null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("exactly one");
        assertThatThrownBy(() -> new RepositorySource("https://host/a/b", HASH, "v1"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("exactly one");
    }

    @ParameterizedTest
    @ValueSource(strings = {"main", "500158f7", "500158f732419217507c7656904b8e6aa1bcc0dz"})
    @DisplayName("rejects branches and short hashes as commit")
    void shouldRejectNonFullHash(final String commit) {
        assertThatThrownBy(() -> new RepositorySource("https://host/a/b", commit, null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("full hash");
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "https://github.com/", "https://github.com"})
    @DisplayName("rejects an address without path")
    void shouldRejectAddressWithoutPath(final String url) {
        assertThatThrownBy(() -> new RepositorySource(url, HASH, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RepositorySource(null, HASH, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("accepts a 64 digit hash of a SHA-256 repository")
    void shouldAcceptSha256() {
        final String hash = "a".repeat(64);
        assertThat(new RepositorySource("https://host/a/b", hash, null).commit()).isEqualTo(hash);
    }
}
