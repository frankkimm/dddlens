package de.kimmlingen.dddlens.domain.module;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("ModuleCutService")
class ModuleCutServiceTest {

    private static final Map<ModuleLayer, Integer> ALL = Map.of(ModuleLayer.DOMAIN, 4, ModuleLayer.APPLICATION, 2,
        ModuleLayer.OUTBOUND_ADAPTER, 1);

    private final ModuleLayerService layers = new ModuleLayerService();

    private final ModuleRuleService rules = new ModuleRuleService();

    private static ModuleInfo module(final String name, final String group) {
        return new ModuleInfo(name, "com.example:" + name, true, null, null, false, null, group);
    }

    private static ModuleDependency dependency(final String from, final String to) {
        return new ModuleDependency(from, to, "compile", null);
    }

    private ModuleFacts assign(final List<ModuleInfo> modules, final List<ModuleDependency> dependencies,
            final Map<String, Map<ModuleLayer, Integer>> counts) {
        return layers.assign(new ModuleFacts(modules, dependencies, null, null), counts, ModuleSettings.defaults());
    }

    @Test
    @DisplayName("takes modules and aggregating modules with three layers and a name without layer as subjects")
    void shouldTellTheSubjects() {
        final ModuleFacts facts = assign(List.of(module("shop-catalog", null), module("shop-billing", null),
            module("shipping-domain", "shop-shipping"), module("shipping-application", "shop-shipping"),
            module("shipping-adapter", "shop-shipping"), module("shop-shared", null)), List.of(
                dependency("shop-catalog", "shop-shared"), dependency("shipping-domain", "shop-shared"),
                dependency("shop-billing", "shop-catalog")), Map.of("shop-catalog", ALL, "shop-billing", ALL,
                    "shipping-domain", Map.of(ModuleLayer.DOMAIN, 3), "shipping-application",
                    Map.of(ModuleLayer.APPLICATION, 2), "shipping-adapter", Map.of(ModuleLayer.INBOUND_ADAPTER, 1),
                    "shop-shared", Map.of(ModuleLayer.DOMAIN, 2)));

        final ModuleCut cut = facts.cut();

        assertThat(cut.sliced()).isTrue();
        assertThat(cut.subjects()).extracting(ModuleCut.Unit::name, ModuleCut.Unit::modules,
            ModuleCut.Unit::aggregating).containsExactly(tuple("shop-billing", List.of("shop-billing"), false),
                tuple("shop-catalog", List.of("shop-catalog"), false), tuple("shop-shipping",
                    List.of("shipping-adapter", "shipping-application", "shipping-domain"), true));
        assertThat(cut.subjects().getLast().layers()).containsExactly(ModuleLayer.DOMAIN, ModuleLayer.APPLICATION,
            ModuleLayer.INBOUND_ADAPTER);
        assertThat(cut.shared()).extracting(ModuleCut.Unit::name).containsExactly("shop-shared");
        assertThat(cut.inSubject("shipping-domain")).isTrue();
        assertThat(cut.inSubject("shop-shared")).isFalse();
    }

    @Test
    @DisplayName("needs two subjects, three layers and a name without layer; core names no layer")
    void shouldNeedTwoSubjects() {
        final Map<String, Map<ModuleLayer, Integer>> counts = Map.of("billing", ALL, "order-core", ALL,
            "shop-domain", ALL, "shipping", Map.of(ModuleLayer.DOMAIN, 1, ModuleLayer.APPLICATION, 1));
        assertThat(assign(List.of(module("billing", null), module("shipping", null), module("shop-domain", null)),
            null, counts).cut()).isEqualTo(ModuleCut.NONE);
        assertThat(assign(List.of(module("billing", null), module("order-core", null)), null, counts).cut()
            .subjects()).extracting(ModuleCut.Unit::name).containsExactly("billing", "order-core");
        assertThat(ModuleCutService.namesLayer("shop-adapter-out-jpa")).isTrue();
        assertThat(ModuleCutService.namesLayer("shop.web")).isTrue();
        assertThat(ModuleCutService.namesLayer("order-core")).isFalse();
    }

    @Test
    @DisplayName("takes the modules of an aggregating module over subjects one by one; a shared unit needs two users")
    void shouldTakeTheModulesOfAnAggregatingModuleOverSubjects() {
        final ModuleCut cut = assign(List.of(module("billing", "services"), module("shipping", "services"),
            module("common", null), module("util", null)), List.of(dependency("billing", "common"),
                dependency("shipping", "common"), dependency("billing", "util")), Map.of("billing", ALL,
                    "shipping", ALL, "common", Map.of(ModuleLayer.DOMAIN, 1))).cut();

        assertThat(cut.subjects()).extracting(ModuleCut.Unit::name).containsExactly("billing", "shipping");
        assertThat(cut.shared()).extracting(ModuleCut.Unit::name).containsExactly("common");
    }

    @Test
    @DisplayName("takes an aggregating module whose modules name two layers as subject, also without roles")
    void shouldTellSubjectsByTheNamesOfTheModules() {
        final ModuleCut cut = assign(List.of(module("catalog-domain", "catalog-modules"),
            module("catalog-jdbc", "catalog-modules"), module("catalog-spring-boot-starter", "catalog-modules"),
            module("delivery-domain", "delivery-modules"), module("delivery-listeners", "delivery-modules"),
            module("common-events", "common-modules"), module("common-primitives", "common-modules"),
            module("ecommerce-application", null)), List.of(dependency("catalog-domain", "common-primitives"),
                dependency("delivery-domain", "common-events")), Map.of("delivery-domain",
                    Map.of(ModuleLayer.DOMAIN, 3))).cut();

        assertThat(cut.subjects()).extracting(ModuleCut.Unit::name, ModuleCut.Unit::named, ModuleCut.Unit::layers)
            .containsExactly(tuple("catalog-modules", true, List.of(ModuleLayer.DOMAIN,
                ModuleLayer.INBOUND_ADAPTER)), tuple("delivery-modules", true, List.of(ModuleLayer.DOMAIN,
                    ModuleLayer.INBOUND_ADAPTER)));
        assertThat(cut.shared()).extracting(ModuleCut.Unit::name).containsExactly("common-modules");
        assertThat(ModuleCutService.namedLayer("portal-use-cases")).contains(ModuleLayer.APPLICATION);
        assertThat(ModuleCutService.namedLayer("catalog-spring-boot-starter")).contains(ModuleLayer.CONFIGURATION);
        assertThat(ModuleCutService.namedLayer("primitives")).isEmpty();
        assertThat(ModuleCutService.namesLayer("delivery-listeners")).isTrue();
    }

    @Test
    @DisplayName("reports no mixed module that holds a subject, but one outside the subjects")
    void shouldNotReportSubjectsAsUndetermined() {
        final Map<String, Map<ModuleLayer, Integer>> counts = new java.util.HashMap<>(Map.of("billing", ALL,
            "shipping", ALL));
        final Map<ModuleLayer, Integer> mixed = new EnumMap<>(ModuleLayer.class);
        mixed.put(ModuleLayer.DOMAIN, 1);
        mixed.put(ModuleLayer.APPLICATION, 1);
        counts.put("shop-misc", mixed);
        final List<ModuleInfo> modules = new ArrayList<>(List.of(module("billing", null), module("shipping", null),
            module("shop-misc", null)));

        final ModuleFacts checked = rules.check(assign(modules, null, counts), ModuleSettings.defaults());

        assertThat(checked.violations()).extracting(ModuleViolation::kind, ModuleViolation::module)
            .containsExactly(tuple(ModuleViolation.Kind.UNDETERMINED, "shop-misc"));
        assertThat(checked.cut().sliced()).isTrue();
    }
}
