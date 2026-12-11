package de.kimmlingen.dddlens.domain.wizard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Regeln des Wizards")
class WizardPolicyTest {

    private final WizardPolicy policy = new WizardPolicy();

    private static ProjectFacts maven(final boolean classes, final String configFile) {
        return new ProjectFacts("C:/work/order-service", false, true, true, classes, "order-service", "1.4.0",
            List.of(new ProjectFacts.Module("com.example:order-parent", false, "pom"),
                new ProjectFacts.Module("com.example:order-domain", true, "jar"),
                new ProjectFacts.Module("com.example:order-adapter", true, "jar")), configFile, null, null);
    }

    private static ProjectFacts remote(final boolean maven) {
        return new ProjectFacts("https://github.com/example/shop.git", true, true, maven, false, null, null,
            List.of(), null, "0123456789012345678901234567890123456789", null);
    }

    @Test
    @DisplayName("schlägt für ein Maven-Projekt Bauen vor, mit vorhandenen Klassen zuerst die Artefakte")
    void shouldProposeTheWaysOfAMavenProject() {
        assertThat(policy.kinds(maven(false, null))).containsExactly(SourceKind.MAVEN_BUILD, SourceKind.SOURCES,
            SourceKind.CUSTOM_BUILD);
        assertThat(policy.kinds(maven(true, null))).first().isEqualTo(SourceKind.ARTIFACTS);
        assertThat(policy.kinds(remote(true))).containsExactly(SourceKind.FETCH_SOURCES, SourceKind.FETCH_BUILD);
        assertThat(policy.kinds(remote(false))).containsExactly(SourceKind.FETCH_SOURCES);
        assertThat(policy.kinds(new ProjectFacts("C:/missing", false, false, false, false, null, null, null, null,
            null, "not found"))).isEmpty();
        assertThat(SourceKind.SOURCES.reliability()).isEqualTo(Reliability.MEDIUM);
        assertThat(SourceKind.SOURCES.source()).isEqualTo("sources");
        assertThat(SourceKind.FETCH_BUILD.source()).isEqualTo("classes");
        assertThat(SourceKind.FETCH_BUILD.remote()).isTrue();
    }

    @Test
    @DisplayName("schlägt für ein gelesenes Projekt ohne POM Quelltext vor, mit Klassen zuerst die Artefakte")
    void shouldProposeTheWaysOfAProjectWithoutPom() {
        final List<ProjectFacts.Module> modules = List.of(new ProjectFacts.Module("com.example:app", true, "jar"));
        final ProjectFacts built = new ProjectFacts("C:/work/app", false, true, false, true, "app", "1.0", modules,
            null, null, null);
        final ProjectFacts source = new ProjectFacts("C:/work/app", false, true, false, false, "app", "1.0", modules,
            null, null, null);

        assertThat(policy.kinds(built)).containsExactly(SourceKind.ARTIFACTS, SourceKind.SOURCES,
            SourceKind.CUSTOM_BUILD);
        assertThat(policy.kinds(source)).containsExactly(SourceKind.SOURCES, SourceKind.CUSTOM_BUILD);
        assertThat(policy.propose(source, Set.of()).analysed()).containsExactly("com.example:app");
    }

    @Test
    @DisplayName("belegt Name, Version, Build-Befehl, Module und Ablage der Konfiguration vor")
    void shouldProposeTheValues() {
        final ProjectDraft draft = policy.propose(maven(false, null), Set.of());

        assertThat(draft.name()).isEqualTo("order-service");
        assertThat(draft.version()).isEqualTo("1.4.0");
        assertThat(draft.buildCommand()).isEqualTo(WizardPolicy.MAVEN_BUILD);
        assertThat(draft.analysed()).containsExactly("com.example:order-domain", "com.example:order-adapter");
        assertThat(draft.configPlace()).isEqualTo(ConfigPlace.DOCUMENTATION);
        assertThat(policy.propose(maven(false, "dddlens.yaml"), Set.of()).configPlace())
            .isEqualTo(ConfigPlace.PROJECT);
        assertThat(policy.propose(maven(false, null), Set.of("order-service", "order-service-2")).name())
            .isEqualTo("order-service-3");
        final ProjectDraft fetched = policy.propose(remote(false), Set.of());
        assertThat(fetched.name()).isEqualTo("shop");
        assertThat(fetched.version()).startsWith("0123");
        assertThat(fetched.buildCommand()).isNull();
        assertThat(policy.propose(new ProjectFacts("C:/x", false, false, false, false, null, null, null, null,
            null, null), Set.of())).isNull();
    }

    @Test
    @DisplayName("meldet fehlende und widersprüchliche Angaben je Feld")
    void shouldCheckTheValues() {
        final ProjectFacts facts = maven(false, null);
        assertThat(policy.check(policy.propose(facts, Set.of()), facts, Set.of())).isEmpty();

        final ProjectDraft wrong = new ProjectDraft(facts.location(), SourceKind.FETCH_BUILD, "a b", null, " ",
            List.of("com.example:unknown"), List.of("com.example:unknown"), ConfigPlace.PROJECT, null);
        assertThat(policy.check(wrong, facts, Set.of())).extracting(WizardPolicy.Problem::code).containsExactly(
            WizardPolicy.Problem.INVALID_NAME, WizardPolicy.Problem.KIND_NOT_POSSIBLE,
            WizardPolicy.Problem.BUILD_COMMAND_MISSING, WizardPolicy.Problem.STATE_MISSING,
            WizardPolicy.Problem.UNKNOWN_MODULE, WizardPolicy.Problem.MODULE_TWICE,
            WizardPolicy.Problem.CONFIG_PLACE);
        final ProjectDraft nothing = new ProjectDraft(facts.location(), SourceKind.SOURCES, "order-service", null,
            null, List.of(), List.of(), null, null);
        assertThat(policy.check(nothing, facts, Set.of("order-service"))).extracting(WizardPolicy.Problem::code)
            .containsExactly(WizardPolicy.Problem.NAME_TAKEN, WizardPolicy.Problem.NOTHING_ANALYSED);
        assertThat(policy.duplicates(List.of(nothing, nothing))).containsExactly("order-service");
    }
}
