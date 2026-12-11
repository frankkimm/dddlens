package de.kimmlingen.dddlens.application.rolemodel.service;

import de.kimmlingen.dddlens.application.rolemodel.model.ModulePom;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ModulePomPort;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ModuleDependency;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import de.kimmlingen.dddlens.domain.module.ModuleSettings;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("ModuleFactsService")
class ModuleFactsServiceTest {

    private static final String REPO = "/home/me/.m2/repository/";
    private static final String DOMAIN = REPO + "com/example/shop/shop-domain/1.0/shop-domain-1.0.jar";
    private static final String APPLICATION = REPO + "com/example/shop/shop-application/1.0/shop-application-1.0.jar";
    private static final String WEB = REPO + "com/example/shop/shop-adapter-web/1.0/shop-adapter-web-1.0.jar";
    private static final String JPA = REPO + "com/example/shop/shop-adapter-jpa/1.0/shop-adapter-jpa-1.0.jar";
    private static final String LIBRARY = REPO + "org/example/lib/lib-core/2.0/lib-core-2.0.jar";

    private final List<Collection<String>> reads = new ArrayList<>();

    private final ModulePomPort poms = origins -> {
        reads.add(List.copyOf(origins));
        final Map<String, ModulePom> found = new LinkedHashMap<>();
        origins.forEach(origin -> {
            switch (origin) {
                case DOMAIN -> found.put(origin, new ModulePom("com.example.shop", "shop-domain", List.of()));
                case APPLICATION -> found.put(origin, new ModulePom("com.example.shop", "shop-application",
                    List.of(new ModulePom.Dependency("com.example.shop", "shop-domain", null))));
                case WEB -> found.put(origin, new ModulePom("com.example.shop", "shop-adapter-web",
                    List.of(new ModulePom.Dependency("com.example.shop", "shop-application", null),
                        new ModulePom.Dependency("org.example.lib", "lib-core", null))));
                case JPA -> found.put(origin, new ModulePom("com.example.shop", "shop-adapter-jpa",
                    List.of(new ModulePom.Dependency("com.example.shop", "shop-application", "provided"))));
                case LIBRARY -> found.put(origin, new ModulePom("org.example.lib", "lib-core", List.of()));
                default -> {
                    // no POM next to the entry
                }
            }
        });
        return found;
    };

    private final ModuleFactsService service = new ModuleFactsService(poms);

    @Test
    @DisplayName("shows the modules of the project on the class path as not analysed, with their dependencies")
    void shouldShowModulesOfTheProjectOnTheClasspath() {
        final ModuleFacts facts = service.read(types(), ModuleSettings.defaults(), List.of(DOMAIN, WEB, JPA, LIBRARY));

        assertThat(facts.modules()).extracting(ModuleInfo::name, ModuleInfo::analysed).containsExactlyInAnyOrder(
            tuple("shop-application", true),
            tuple("shop-domain", true),
            tuple("shop-adapter-web", false),
            tuple("shop-adapter-jpa", false));
        assertThat(facts.modules()).filteredOn(module -> module.name().equals("shop-adapter-web"))
            .extracting(ModuleInfo::coordinate).containsExactly("com.example.shop:shop-adapter-web");
        assertThat(facts.dependencies()).extracting(ModuleDependency::from, ModuleDependency::to)
            .containsExactlyInAnyOrder(tuple("shop-application", "shop-domain"),
                tuple("shop-adapter-web", "shop-application"),
                tuple("shop-adapter-jpa", "shop-application"));
        assertThat(reads.getLast()).contains(WEB, JPA).doesNotContain(LIBRARY);
    }

    @Test
    @DisplayName("names a library of an analysed module whose technology is switched off")
    void shouldNameLibrariesOfSwitchedOffTechnologies() {
        final ModuleFactsService withHints = new ModuleFactsService(poms,
            TechnologyHints.NONE.withSwitchedOff(Map.of("org.example.lib", "acme-lib")));
        final ModuleFacts facts = withHints.read(List.of(type("OrderController", WEB), type("Order", DOMAIN)),
            ModuleSettings.defaults());

        assertThat(withHints.withoutExtension(facts)).extracting(Finding::category, Finding::arguments)
            .containsExactly(tuple(FindingCategory.LIBRARY_WITHOUT_EXTENSION,
                List.of("shop-adapter-web", "org.example.lib:lib-core", "acme-lib")));
        assertThat(service.withoutExtension(facts)).isEmpty();
    }

    @Test
    @DisplayName("keeps the modules as before without a class path")
    void shouldKeepTheModulesWithoutClasspath() {
        assertThat(service.read(types(), ModuleSettings.defaults()).modules()).extracting(ModuleInfo::name)
            .containsExactlyInAnyOrder("shop-application", "shop-domain");
        assertThat(service.read(List.of(type("Order", DOMAIN)), ModuleSettings.defaults(), List.of(WEB)))
            .isEqualTo(ModuleFacts.NONE);
    }

    @Test
    @DisplayName("names a class folder by the artifact in the POM of its module, not by the name of its folder")
    void shouldNameClassFoldersByTheirArtifact() {
        final String persistence = "/work/shop/persistence/target/classes";
        final ModuleFactsService named = new ModuleFactsService(origins -> {
            final Map<String, ModulePom> found = new LinkedHashMap<>(poms.read(origins));
            if (origins.contains(persistence)) {
                found.put(persistence, new ModulePom("com.example.shop", "shop-adapter-jpa",
                    List.of(new ModulePom.Dependency("com.example.shop", "shop-application", null))));
            }
            return found;
        });

        assertThat(named.moduleNames(List.of(persistence, DOMAIN, ""))).containsExactlyInAnyOrderEntriesOf(Map.of(
            persistence, "shop-adapter-jpa", DOMAIN, "shop-domain"));
        assertThat(named.moduleOfType(List.of(type("OrderEntity", persistence), type("Order", DOMAIN))))
            .containsEntry(TypeRef.of("com.example.shop.OrderEntity"), "shop-adapter-jpa");
        assertThat(named.read(List.of(type("OrderEntity", persistence), type("PlaceOrder", APPLICATION)),
            ModuleSettings.defaults()).modules()).extracting(ModuleInfo::name)
            .contains("shop-adapter-jpa", "shop-application").doesNotContain("persistence");
    }

    @Test
    @DisplayName("puts a module into its nearest aggregating module below the one above all analysed modules")
    void shouldTellTheAggregatingModule() {
        final Map<String, ModulePom> poms = new LinkedHashMap<>();
        poms.put("catalog-domain", pom("catalog-domain", "catalog-modules", "sales-modules", "shop", "outer"));
        poms.put("payment-jdbc", pom("payment-jdbc", "payment-modules", "shop", "outer"));
        poms.put("shop-shared", pom("shop-shared", "shop", "outer"));
        poms.put("from-archive", new ModulePom("com.example", "from-archive", List.of()));

        assertThat(ModuleFactsService.aggregatingModules(poms)).containsExactlyInAnyOrderEntriesOf(Map.of(
            "catalog-domain", "catalog-modules", "payment-jdbc", "payment-modules"));
        assertThat(ModuleFactsService.aggregatingModules(Map.of("one", pom("one", "shop")))).isEmpty();
    }

    private static ModulePom pom(final String artifactId, final String... aggregators) {
        return new ModulePom("com.example", artifactId, List.of(), List.of(aggregators));
    }

    private static List<TypeInfo> types() {
        return List.of(type("Order", DOMAIN), type("PlaceOrder", APPLICATION));
    }

    private static TypeInfo type(final String name, final String origin) {
        return new TypeInfo(TypeRef.of("com.example.shop." + name), TypeKind.CLASS, new TreeSet<>(), null, List.of(),
            List.of(), null, origin);
    }
}
