package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Frontend;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.system.SystemFixtures.ROOT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.order;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.payment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Systems of the boxes")
class SystemGroupingTest {

    private static Application application(final String name, final String system) {
        final Application plain = SystemFixtures.application(name);
        return new Application(plain.name(), plain.version(), plain.analysis(), plain.classpath(), plain.configFile(),
            plain.output(), plain.build(), plain.strict(), plain.pathPrefix(), plain.classification(), plain.project(),
            plain.basePackage(), system);
    }

    private static Workspace workspace(final List<ExternalSystem> externals, final List<Frontend> frontends,
            final Application... applications) {
        return new Workspace(ROOT.resolve("dddlens-workspace.yaml"), List.of(applications), null, externals,
            List.of(), null, null, null, frontends);
    }

    private static SystemModel assembled(final Workspace workspace, final Catalog catalog) {
        final SystemModel system = new SystemAssembler(List.of()).assemble(workspace, List.of(
            ApplicationInput.analysed("order", order()), ApplicationInput.analysed("payment", payment())));
        return catalog == null ? system : system.withDeployment(null, catalog, List.of());
    }

    private static CatalogEntry entry(final CatalogEntry.Kind kind, final String name, final String title,
            final String system) {
        return new CatalogEntry(kind, name, title, null, null, system, null, null, null, null, null, null, null,
            null, "catalog-info.yaml");
    }

    @Test
    @DisplayName("lässt eine Übersicht ohne Systemangaben unverändert")
    void shouldLeaveOverviewWithoutSystems() {
        final Workspace workspace = workspace(List.of(), List.of(), application("order", null),
            application("payment", null));
        final SystemModel system = assembled(workspace, null);

        assertThat(new SystemGrouping().apply(system, workspace)).isSameAs(system);
        assertThat(system.groups()).isEqualTo(SystemGroups.NONE);
    }

    @Test
    @DisplayName("ordnet Anwendungen, Frontends und externe Systeme ihren Systemen zu, Farben nach Namen")
    void shouldAssignSystemsWithColorsByName() {
        final ExternalSystem bank = new ExternalSystem("bank", ExternalSystem.Kind.PARTNER, null, null,
            SystemStatus.ACTIVE, null, null, "billing");
        final ExternalSystem archive = new ExternalSystem("archive", ExternalSystem.Kind.PARTNER, null, null,
            SystemStatus.ACTIVE, null, null, null);
        final Frontend web = new Frontend("shop-web", Path.of("web"), List.of(), List.of(), List.of(), null, "shop");
        final Workspace workspace = workspace(List.of(bank, archive), List.of(web), application("order", "shop"),
            application("payment", null));
        final Catalog catalog = new Catalog(List.of(entry(CatalogEntry.Kind.COMPONENT, "payment-service", null,
            "billing"), entry(CatalogEntry.Kind.PRODUCT_SYSTEM, "billing", "Billing", null)),
            Map.of("payment", "payment-service"));

        final SystemModel system = new SystemGrouping().apply(assembled(workspace, catalog), workspace);

        assertThat(system.groups().systems()).extracting(SystemMembership::system, SystemMembership::title,
            SystemMembership::origin, member -> member.color().hex()).containsExactly(
                org.assertj.core.groups.Tuple.tuple("billing", "Billing", SystemMembership.Origin.WORKSPACE,
                    "#0A47B5"),
                org.assertj.core.groups.Tuple.tuple("shop", "shop", SystemMembership.Origin.WORKSPACE, "#853D00"));
        assertThat(system.groups().of(MemberRef.application("order"))).map(SystemMembership::system)
            .contains("shop");
        assertThat(system.groups().of(MemberRef.application("payment"))).map(SystemMembership::system)
            .contains("billing");
        assertThat(system.groups().of(MemberRef.frontend("shop-web"))).map(SystemMembership::system)
            .contains("shop");
        assertThat(system.groups().of(MemberRef.external("bank"))).map(SystemMembership::system)
            .contains("billing");
        assertThat(system.groups().of(MemberRef.external("archive"))).isEmpty();
        assertThat(system.groups().someWithout(List.of(MemberRef.external("archive")))).isTrue();
        assertThat(system.findings()).noneMatch(finding -> finding.category() == Category.SYSTEM_DIFFERS_FROM_CATALOG);
    }

    @Test
    @DisplayName("nimmt das System aus dem Katalog, wenn der Workspace keines nennt")
    void shouldTakeSystemFromCatalog() {
        final Workspace workspace = workspace(List.of(), List.of(), application("order", null),
            application("payment", null));
        final Catalog catalog = new Catalog(List.of(entry(CatalogEntry.Kind.COMPONENT, "payment-service", null,
            "billing"), entry(CatalogEntry.Kind.PRODUCT_SYSTEM, "billing", "Billing", null)),
            Map.of("payment", "payment-service"));

        final SystemModel system = new SystemGrouping().apply(assembled(workspace, catalog), workspace);

        assertThat(system.groups().systems()).singleElement().satisfies(member -> {
            assertThat(member.system()).isEqualTo("billing");
            assertThat(member.title()).isEqualTo("Billing");
            assertThat(member.origin()).isEqualTo(SystemMembership.Origin.CATALOG);
            assertThat(member.origin().label()).isEqualTo("catalog");
            assertThat(member.color()).isEqualTo(SystemColor.at(0));
        });
        assertThat(system.groups().of(MemberRef.application("order"))).isEmpty();
    }

    @Test
    @DisplayName("meldet eine Abweichung vom Katalog als INFO, der Workspace gewinnt")
    void shouldReportDifferenceFromCatalog() {
        final Workspace workspace = workspace(List.of(), List.of(), application("order", null),
            application("payment", "payments"));
        final Catalog catalog = new Catalog(List.of(entry(CatalogEntry.Kind.COMPONENT, "payment-service", null,
            "billing")), Map.of("payment", "payment-service"));

        final SystemModel system = new SystemGrouping().apply(assembled(workspace, catalog), workspace);

        assertThat(system.groups().of(MemberRef.application("payment"))).map(SystemMembership::system)
            .contains("payments");
        assertThat(system.findings()).filteredOn(finding -> finding.category()
            == Category.SYSTEM_DIFFERS_FROM_CATALOG).singleElement().satisfies(finding -> {
                assertThat(finding.severity()).isEqualTo(Severity.INFO);
                assertThat(finding.participant()).isEqualTo("payment");
                assertThat(finding.message()).isEqualTo("payment belongs to the system payments in the workspace,"
                    + " its component in the catalogue to billing; the workspace wins, align the two");
            });
    }

    @Test
    @DisplayName("meldet ein externes System mit abweichender Katalog-Komponente ohne Anwendung als Teilnehmer")
    void shouldReportDifferenceOfExternalSystem() {
        final ExternalSystem bank = new ExternalSystem("bank", ExternalSystem.Kind.PARTNER, null, null,
            SystemStatus.PLANNED, null, null, "banking");
        final Workspace workspace = workspace(List.of(bank), List.of(), application("order", null),
            application("payment", null));
        final Catalog catalog = new Catalog(List.of(entry(CatalogEntry.Kind.COMPONENT, "bank", null, "core-bank")),
            Map.of());

        final SystemModel system = new SystemGrouping().apply(assembled(workspace, catalog), workspace);

        assertThat(system.findings()).filteredOn(finding -> finding.category()
            == Category.SYSTEM_DIFFERS_FROM_CATALOG).singleElement().satisfies(finding -> {
                assertThat(finding.participant()).isEmpty();
                assertThat(finding.subject()).isEqualTo("bank");
            });
    }

    @Test
    @DisplayName("wiederholt die Farben ab dem neunten System und meldet das als INFO")
    void shouldRepeatColorsAfterEightSystems() {
        final List<ExternalSystem> externals = new ArrayList<>();
        for (int index = 0; index < 9; index++) {
            externals.add(new ExternalSystem("partner-" + index, ExternalSystem.Kind.PARTNER, null, null,
                SystemStatus.ACTIVE, null, null, "system-" + (char) ('a' + index)));
        }
        final Workspace workspace = workspace(externals, List.of(), application("order", null),
            application("payment", null));

        final SystemModel system = new SystemGrouping().apply(assembled(workspace, null), workspace);

        assertThat(system.groups().systems()).hasSize(9);
        assertThat(system.groups().systems().get(8).color()).isEqualTo(SystemColor.at(0));
        assertThat(system.findings()).filteredOn(finding -> finding.category() == Category.SYSTEM_COLORS_REPEATED)
            .singleElement().satisfies(finding -> {
                assertThat(finding.severity()).isEqualTo(Severity.INFO);
                assertThat(finding.subject()).isEqualTo("system-i");
                assertThat(finding.message()).isEqualTo("9 systems share 8 colors: system-a and system-i have the"
                    + " same color; the legend names each system with its color");
            });
    }

    @Test
    @DisplayName("prüft den Namen eines Systems")
    void shouldCheckSystemName() {
        assertThatThrownBy(() -> application("order", "shop web")).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("application order");
        assertThat(application("order", " ").system()).isNull();
        assertThat(application("order", " shop ").system()).isEqualTo("shop");
    }

    @Test
    @DisplayName("prüft die Bausteine der Systemangabe")
    void shouldValidateParts() {
        assertThat(SystemColor.at(9)).isEqualTo(new SystemColor(1, "#853D00"));
        assertThatThrownBy(() -> new SystemColor(-1, "#000000")).isInstanceOf(IllegalArgumentException.class);
        assertThat(MemberRef.application("a")).isLessThan(MemberRef.frontend("a"));
        assertThat(MemberRef.frontend("b")).isGreaterThan(MemberRef.frontend("a"));
        assertThat(SystemGroups.NONE.isEmpty()).isTrue();
        assertThat(SystemGroups.NONE.someWithout(List.of(MemberRef.application("a")))).isFalse();
        assertThat(SystemMembership.Origin.WORKSPACE.label()).isEqualTo("workspace");
    }

    @Test
    @DisplayName("findet das System eines Kastens nach Namen, ein analysiertes Frontend auch als Anwendung")
    void shouldFindTheSystemOfABox() {
        final SystemMembership shop = new SystemMembership("shop", "shop", SystemMembership.Origin.WORKSPACE,
            SystemColor.at(1));
        final SystemMembership billing = new SystemMembership("billing", "Billing", SystemMembership.Origin.CATALOG,
            SystemColor.at(0));
        final SystemGroups groups = new SystemGroups(List.of(billing, shop), Map.of(MemberRef.frontend("web"), shop,
            MemberRef.external("bank"), billing, MemberRef.application("order"), shop));

        assertThat(groups.ofBox("web", false)).contains(shop);
        assertThat(groups.ofBox("web", true)).contains(shop);
        assertThat(groups.ofBox("bank", true)).contains(billing);
        assertThat(groups.ofBox("bank", false)).isEmpty();
        assertThat(groups.ofBox("order", false)).contains(shop);
        assertThat(groups.ofBox("mail", true)).isEmpty();
        // the entry of the frontend wins over a component of the catalogue with its name
        final SystemGroups both = new SystemGroups(List.of(billing, shop), Map.of(MemberRef.frontend("web"), shop,
            MemberRef.application("web"), billing));
        assertThat(both.ofBox("web", false)).contains(shop);
    }
}
