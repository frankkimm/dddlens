package de.kimmlingen.dddlens.domain.module;

import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Module services")
class ModuleServicesTest {

    private final ModuleLayerService layers = new ModuleLayerService();

    private final ModuleRuleService rules = new ModuleRuleService();

    @Nested
    @DisplayName("ModuleLayerService")
    class Layers {

        @Test
        @DisplayName("takes the layer of 60 % of the types with a role, otherwise mixed, without types undetermined")
        void shouldAssignTheLayerFromTheShares() {
            final ModuleFacts facts = layers.assign(new ModuleFacts(List.of(module("domain"), module("shared"),
                module("edge"), module("empty"), module("boot")), null, null, null), Map.of(
                    "domain", Map.of(ModuleLayer.DOMAIN, 3, ModuleLayer.APPLICATION, 2),
                    "shared", Map.of(ModuleLayer.DOMAIN, 2, ModuleLayer.APPLICATION, 2, ModuleLayer.INBOUND_ADAPTER, 1),
                    "edge", Map.of(ModuleLayer.INBOUND_ADAPTER, 1)),
                new ModuleSettings(true, true, null, Map.of("boot", ModuleLayer.CONFIGURATION), null, null));

            assertThat(facts.modules()).extracting(ModuleInfo::name, ModuleInfo::layer, ModuleInfo::configured)
                .containsExactly(tuple("boot", ModuleLayer.CONFIGURATION, true),
                    tuple("domain", ModuleLayer.DOMAIN, false), tuple("edge", ModuleLayer.INBOUND_ADAPTER, false),
                    tuple("empty", ModuleLayer.UNDETERMINED, false), tuple("shared", ModuleLayer.MIXED, false));
            assertThat(facts.module("domain").orElseThrow().shares()).containsExactly(
                new LayerShare(ModuleLayer.DOMAIN, 3, 60), new LayerShare(ModuleLayer.APPLICATION, 2, 40));
            assertThat(facts.module("domain").orElseThrow().typesWithRole()).isEqualTo(5);
            assertThat(facts.possibleParts()).containsExactly("shared");
            assertThat(facts.active()).isTrue();
            assertThat(ModuleFacts.NONE.active()).isFalse();
        }

        @Test
        @DisplayName("counts inbound and outbound adapters as one layer for the possible parts")
        void shouldNotTakeAnAdapterModuleForAPart() {
            final ModuleFacts facts = layers.assign(new ModuleFacts(List.of(module("adapter"), module("model")), null,
                null, null), Map.of("adapter", Map.of(ModuleLayer.APPLICATION, 4, ModuleLayer.INBOUND_ADAPTER, 4,
                    ModuleLayer.OUTBOUND_ADAPTER, 3)), ModuleSettings.defaults());

            assertThat(facts.module("adapter").orElseThrow().layer()).isEqualTo(ModuleLayer.MIXED);
            assertThat(facts.possibleParts()).isEmpty();
        }

        @Test
        @DisplayName("tells the layer of a role")
        void shouldTellTheLayerOfARole() {
            assertThat(ModuleLayerService.layerOf(Role.AGGREGATE_ROOT)).contains(ModuleLayer.DOMAIN);
            assertThat(ModuleLayerService.layerOf(Role.REPOSITORY)).contains(ModuleLayer.APPLICATION);
            assertThat(ModuleLayerService.layerOf(Role.PRIMARY_ADAPTER)).contains(ModuleLayer.INBOUND_ADAPTER);
            assertThat(ModuleLayerService.layerOf(Role.SECONDARY_ADAPTER)).contains(ModuleLayer.OUTBOUND_ADAPTER);
        }
    }

    @Nested
    @DisplayName("ModuleRuleService")
    class Rules {

        @Test
        @DisplayName("accepts dependencies inwards and finds those outwards, between adapters and on frameworks")
        void shouldCheckTheDirection() {
            final ModuleFacts facts = new ModuleFacts(List.of(
                layered("order-domain", ModuleLayer.DOMAIN, List.of(library("org.springframework", "spring-context",
                    LibraryGroup.FRAMEWORK), library("org.jmolecules", "jmolecules-ddd", LibraryGroup.OTHER),
                    library("com.fasterxml.jackson.core", "jackson-annotations", LibraryGroup.SERIALIZATION))),
                layered("order-application", ModuleLayer.APPLICATION, List.of()),
                layered("order-adapter-web", ModuleLayer.INBOUND_ADAPTER, List.of()),
                layered("order-adapter-persistence", ModuleLayer.OUTBOUND_ADAPTER, List.of()),
                layered("order-shared", ModuleLayer.MIXED, List.of()),
                layered("order-boot", ModuleLayer.CONFIGURATION, List.of()),
                new ModuleInfo("order-api", null, false, null, null, false, null)),
                List.of(dependency("order-application", "order-domain"),
                    dependency("order-domain", "order-adapter-web"),
                    dependency("order-adapter-web", "order-adapter-persistence"),
                    dependency("order-adapter-persistence", "order-adapter-web"),
                    dependency("order-adapter-web", "order-shared"), dependency("order-adapter-web", "order-api"),
                    dependency("order-adapter-web", "order-boot"), dependency("order-application", "order-boot")),
                null, null);
            final ModuleSettings settings = new ModuleSettings(true, true, Severity.ERROR, null, null,
                List.of("com.fasterxml.jackson.core:jackson-annotations"));

            final ModuleFacts checked = rules.check(facts, settings);

            assertThat(checked.dependencies()).extracting(ModuleDependency::from, ModuleDependency::to,
                ModuleDependency::assessment).contains(
                    tuple("order-application", "order-domain", ModuleDependency.Assessment.OK),
                    tuple("order-domain", "order-adapter-web", ModuleDependency.Assessment.OUTWARD),
                    tuple("order-adapter-web", "order-adapter-persistence",
                        ModuleDependency.Assessment.ADAPTERS_COUPLED),
                    tuple("order-adapter-web", "order-shared", ModuleDependency.Assessment.NOT_ASSESSED),
                    tuple("order-adapter-web", "order-api", ModuleDependency.Assessment.NOT_ASSESSED),
                    tuple("order-adapter-web", "order-boot", ModuleDependency.Assessment.OK),
                    tuple("order-application", "order-boot", ModuleDependency.Assessment.OUTWARD));
            assertThat(checked.violations()).extracting(ModuleViolation::kind, ModuleViolation::module,
                ModuleViolation::other).containsExactly(
                    tuple(ModuleViolation.Kind.OUTWARD, "order-application", "order-boot"),
                    tuple(ModuleViolation.Kind.OUTWARD, "order-domain", "order-adapter-web"),
                    tuple(ModuleViolation.Kind.ADAPTERS_COUPLED, "order-adapter-persistence", "order-adapter-web"),
                    tuple(ModuleViolation.Kind.FRAMEWORK_IN_DOMAIN, "order-domain",
                        "org.springframework:spring-context (FRAMEWORK)"),
                    tuple(ModuleViolation.Kind.UNDETERMINED, "order-shared", null));
        }

        @Test
        @DisplayName("names a module whose name suggests another layer, unless the layer is set")
        void shouldNameAMismatchingName() {
            final ModuleFacts facts = new ModuleFacts(List.of(layered("order-web", ModuleLayer.DOMAIN, List.of()),
                new ModuleInfo("order-boot", null, true, null, ModuleLayer.DOMAIN, true, null),
                layered("order-mail", ModuleLayer.OUTBOUND_ADAPTER, List.of())), null, null, null);

            assertThat(rules.check(facts, ModuleSettings.defaults()).violations()).containsExactly(
                new ModuleViolation(ModuleViolation.Kind.NAME_MISMATCH, "order-web", "DOMAIN"));
            assertThat(ModuleRuleService.suggested("shop.persistence.jpa")).contains(ModuleLayer.OUTBOUND_ADAPTER);
            assertThat(ModuleRuleService.suggested("order-adapter-mail")).isEmpty();
            assertThat(ModuleRuleService.suggested("shop-adapter-out-core")).contains(ModuleLayer.OUTBOUND_ADAPTER);
            assertThat(ModuleRuleService.suggested("shop-infrastructure-in-api")).contains(ModuleLayer.INBOUND_ADAPTER);
        }
    }

    @Nested
    @DisplayName("values")
    class Values {

        @Test
        @DisplayName("know the groups of libraries by the longest prefix, also further ones")
        void shouldTellTheGroupsOfLibraries() {
            final LibraryGroups groups = new LibraryGroups(Map.of("org.springframework", LibraryGroup.FRAMEWORK,
                "org.springframework:spring-web", LibraryGroup.WEB, "org.springframework.data", LibraryGroup.PERSISTENCE),
                Map.of("com.example.messaging", LibraryGroup.MESSAGING));

            assertThat(groups.group("org.springframework", "spring-web")).isEqualTo(LibraryGroup.WEB);
            assertThat(groups.group("org.springframework", "spring-context")).isEqualTo(LibraryGroup.FRAMEWORK);
            assertThat(groups.group("org.springframework.data", "spring-data-commons"))
                .isEqualTo(LibraryGroup.PERSISTENCE);
            assertThat(groups.group("com.example.messaging.kafka", "client")).isEqualTo(LibraryGroup.MESSAGING);
            assertThat(groups.group("org.jmolecules", "jmolecules-ddd")).isEqualTo(LibraryGroup.OTHER);
            assertThat(groups.group("org.springframeworkx", "x")).isEqualTo(LibraryGroup.OTHER);
            assertThat(LibraryGroup.ofFileName("http-client")).contains(LibraryGroup.HTTP_CLIENT);
            assertThat(LibraryGroup.OTHER.blockedInDomain()).isFalse();
            assertThat(ModuleLayer.ofFileName("Inbound")).contains(ModuleLayer.INBOUND_ADAPTER);
            assertThat(ModuleLayer.ofFileName(null)).isEmpty();
            assertThat(ModuleLayer.MIXED.checked()).isFalse();
            assertThat(new ExternalDependency("g", "a", null, null)).extracting(ExternalDependency::scope,
                ExternalDependency::group).containsExactly("compile", LibraryGroup.OTHER);
            assertThat(new ModuleDependency("a", "b", null, null).assessment())
                .isEqualTo(ModuleDependency.Assessment.NOT_ASSESSED);
            assertThat(ModuleSettings.defaults()).extracting(ModuleSettings::diagram, ModuleSettings::check,
                ModuleSettings::severity).containsExactly(true, true, Severity.WARNING);
        }
    }

    private static ModuleInfo module(final String name) {
        return new ModuleInfo(name, "com.example:" + name, true, null, null, false, null);
    }

    private static ModuleInfo layered(final String name, final ModuleLayer layer,
            final List<ExternalDependency> external) {
        return new ModuleInfo(name, "com.example:" + name, true, external, layer, false, null);
    }

    private static ExternalDependency library(final String groupId, final String artifactId,
            final LibraryGroup group) {
        return new ExternalDependency(groupId, artifactId, "compile", group);
    }

    private static ModuleDependency dependency(final String from, final String to) {
        return new ModuleDependency(from, to, "compile", null);
    }
}
