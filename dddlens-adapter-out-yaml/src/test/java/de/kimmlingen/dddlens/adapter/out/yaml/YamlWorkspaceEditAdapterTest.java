package de.kimmlingen.dddlens.adapter.out.yaml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.wizard.model.NewApplication;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.UiSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Workspace-Datei der Web-UI bearbeiten")
class YamlWorkspaceEditAdapterTest {

    private static final String EXISTING = """
        # our workspace
        version: 1
        applications:
          # the first one
          - name: first
            directory: shop   # kept
            source: sources
        """;

    private final YamlWorkspaceEditAdapter adapter = new YamlWorkspaceEditAdapter();

    @TempDir
    private Path folder;

    private static NewApplication local(final String name) {
        return new NewApplication(name, "1.0.0", "shop", null, null, null, "sources", name + ".yaml", "out/" + name,
            List.of("com.example:shop"), List.of(), "shop", "mvn -q install");
    }

    private EditableText existing() throws IOException {
        Files.createDirectories(folder.resolve("shop"));
        final Path file = folder.resolve("dddlens-workspace.yaml");
        Files.writeString(file, EXISTING, StandardCharsets.UTF_8);
        return adapter.read(file);
    }

    @Test
    @DisplayName("setzt, ändert und entfernt den Ordner der Kopien und lässt alles übrige unverändert")
    void shouldSetTheFolderOfCopies() throws IOException {
        final EditableText current = existing();

        final String set = adapter.withCheckouts(current, "D:/kopien mit Leerzeichen");
        final EditableText withFolder = new EditableText(current.file(), set, current.fingerprint(),
            current.modified());
        final String changed = adapter.withCheckouts(withFolder, ".cache/copies");
        final String removed = adapter.withCheckouts(new EditableText(current.file(), changed,
            current.fingerprint(), current.modified()), null);

        assertThat(set).contains("checkouts: \"D:/kopien mit Leerzeichen\"\napplications:", "# our workspace",
            "directory: shop   # kept");
        assertThat(changed).contains("checkouts: ").contains(".cache/copies").doesNotContain("D:/kopien");
        assertThat(removed).isEqualTo(EXISTING);
        assertThat(adapter.withCheckouts(current, null)).isEqualTo(EXISTING);
    }

    @Test
    @DisplayName("hängt Anwendungen an und lässt Kommentare und alle übrigen Zeilen unverändert")
    void shouldAppendApplications() throws IOException {
        final String changed = adapter.withApplications(existing(), List.of(local("second")), List.of());

        assertThat(changed).startsWith(EXISTING.strip());
        assertThat(changed).contains("""
              - name: second
                version: 1.0.0
                directory: shop
                source: sources
                config: second.yaml
                output: out/second
                analysis:
                  - "com.example:shop"
                build:
                  directory: shop
                  command: "mvn -q install"
            """.stripTrailing());
    }

    @Test
    @DisplayName("ersetzt eine korrigierte Anwendung und lehnt einen vergebenen Namen ab")
    void shouldReplaceAndRejectTakenNames() throws IOException {
        final EditableText current = existing();
        final String replaced = adapter.withApplications(current, List.of(local("renamed")), List.of("first"));

        assertThat(replaced).contains("# our workspace", "- name: renamed").doesNotContain("name: first");
        assertThatThrownBy(() -> adapter.withApplications(current, List.of(local("first")), List.of()))
            .isInstanceOf(DddlensException.class);
        assertThatThrownBy(() -> adapter.withApplications(current, List.of(local("x")), List.of("missing")))
            .isInstanceOf(DddlensException.class);
    }

    @Test
    @DisplayName("schreibt eine neue Workspace-Datei mit einem geholten Repository vollständig oder gar nicht")
    void shouldCreateANewWorkspace() throws IOException {
        final Path file = folder.resolve("dddlens-workspace.yaml");
        final NewApplication fetched = new NewApplication("shop", null, null, "https://github.com/example/shop.git",
            null, "v1.0", "sources", "shop.yaml", "out/shop", List.of(), List.of(), null, null);

        final String text = adapter.newWorkspace(file, List.of(fetched));
        final EditableText created = adapter.create(file, text);

        assertThat(created.text()).contains("version: 1", "repository:", "url: \"https://github.com/example/shop.git\"",
            "tag: v1.0");
        assertThat(adapter.withUi(created, UiSettings.DEFAULT)).contains("ui:");
        assertThatThrownBy(() -> adapter.create(file, text)).isInstanceOfSatisfying(DddlensException.class,
            problem -> assertThat(problem.code()).isEqualTo(DddlensException.FILE_EXISTS));
        try (var leftovers = Files.list(folder)) {
            assertThat(leftovers.map(path -> path.getFileName().toString())).containsExactly(
                "dddlens-workspace.yaml");
        }
    }

    @Test
    @DisplayName("trägt den Commit hinter directory ein und ersetzt einen vorhandenen, Kommentare bleiben")
    void shouldFixCommits() throws IOException {
        final String hash = "500158f732419217507c7656904b8e6aa1bcc0d6";
        final EditableText current = existing();

        final String once = adapter.withCommits(current, Map.of("first", hash));
        final String twice = adapter.withCommits(new EditableText(current.file(), once, current.fingerprint(),
            current.modified()), Map.of("first", "a".repeat(40)));

        assertThat(once).isEqualTo(EXISTING.replace("    directory: shop   # kept\n",
            "    directory: shop   # kept\n    commit: " + hash + "\n"));
        assertThat(twice).contains("    commit: " + "a".repeat(40) + "\n", "# the first one", "# kept")
            .doesNotContain(hash);
    }

    @Test
    @DisplayName("ordnet Kanäle Vertragskanälen zu, ersetzt dieselbe Angabe und lässt Kommentare stehen")
    void shouldAssignChannels() throws IOException {
        final EditableText current = existing();

        final String once = adapter.withChannelAssignment(current, "first", "events.address", "orderEvents");
        final EditableText assigned = new EditableText(current.file(), once, current.fingerprint(),
            current.modified());
        final String twice = adapter.withChannelAssignment(assigned, "first", "audit", "shop#audit");
        final String replaced = adapter.withChannelAssignment(new EditableText(current.file(), twice,
            current.fingerprint(), current.modified()), "first", "events.address", "shop#orderEvents");

        assertThat(once).contains("# kept", "# the first one",
            "    channels: [{ key: events.address, contract: orderEvents }]");
        assertThat(new YamlWorkspaceAdapter().parse(current.file(), replaced).contracts("first").channels())
            .extracting(channel -> channel.key() + "=" + channel.contract())
            .containsExactly("audit=shop#audit", "events.address=shop#orderEvents");
    }

    @Test
    @DisplayName("ergänzt Beschreibungen unter apis, ohne vorhandene doppelt zu nennen")
    void shouldAddApis() throws IOException {
        final EditableText current = existing();
        final ApiSource file = new ApiSource(ApiSource.Kind.FILE, "../shop/events.yaml");
        final ApiSource jar = new ApiSource(ApiSource.Kind.ARTIFACT, "com.example:events:1.0");

        final String once = adapter.withApis(current, "first", List.of(file));
        final EditableText added = new EditableText(current.file(), once, current.fingerprint(), current.modified());
        final String twice = adapter.withApis(added, "first", List.of(file, jar));

        assertThat(once).contains("# kept", "# the first one", "    apis: [../shop/events.yaml]");
        assertThat(adapter.withApis(added, "first", List.of(file))).isEqualTo(once);
        assertThat(new YamlWorkspaceAdapter().parse(current.file(), twice).contracts("first").apis())
            .containsExactly(file, jar);
    }

    @Test
    @DisplayName("trägt Vertragskanäle eines externen Systems unter receives und sends ein")
    void shouldDeclareChannelsOfExternalSystems() throws IOException {
        final EditableText current = existing();
        final String withPartner = current.text() + """
            externalSystems:
              - name: billing-be   # partner
                kind: partner
                description: liest Ereignisse
            """;
        final EditableText partner = new EditableText(current.file(), withPartner, current.fingerprint(),
            current.modified());

        final String receives = adapter.withExternalChannel(partner, "billing-be", false, "orderEvents", "billing");
        final String sends = adapter.withExternalChannel(new EditableText(current.file(), receives,
            current.fingerprint(), current.modified()), "billing-be", true, "replies", null);

        assertThat(sends).contains("# partner", "receives: [{ contract: orderEvents, subscription: billing }]",
            "sends: [{ contract: replies }]");
        assertThatThrownBy(() -> adapter.withExternalChannel(partner, "unknown", false, "x", null))
            .isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.INVALID_WORKSPACE));
    }
}
