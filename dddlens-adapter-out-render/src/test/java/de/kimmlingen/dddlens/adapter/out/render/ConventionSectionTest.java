package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionEffect;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import de.kimmlingen.dddlens.domain.convention.RedundantEntry;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ConventionSection")
class ConventionSectionTest {

    @Test
    @DisplayName("names the effect of each convention, the switched off ones and the entries that can be left out")
    void shouldReportEffectsSwitchedOffAndRedundant() {
        final ConventionReport report = new ConventionReport(null,
            List.of(new ConventionEffect(Convention.PROFILE_RULES, 2, List.of("Order", "OrderId"))),
            Set.of(Convention.TECHNICAL_PACKAGES),
            List.of(new RedundantEntry("rules", "identities", "profileRules:hexagonal")));

        final List<String> lines = ConventionSection.lines(report, Labels.of("en"));

        assertThat(lines).contains("## Conventions", "| `profileRules` | 2 | `Order`, `OrderId` |",
            "- Convention `technicalPackages` is switched off.", "### Entries that can be left out",
            "| `rules` | `identities` | `profileRules:hexagonal` |");
    }

    @Test
    @DisplayName("writes nothing if the conventions did nothing, so that reports of complete files stay as they were")
    void shouldWriteNothingWithoutEffect() {
        assertThat(ConventionSection.lines(ConventionReport.NONE, Labels.of("en"))).isEmpty();
    }

    @Test
    @DisplayName("speaks German in a German report")
    void shouldSpeakGerman() {
        final ConventionReport report = new ConventionReport(null, null, Set.of(Convention.NESTED_TYPES), null);

        assertThat(ConventionSection.lines(report, Labels.of("de"))).contains("## Konventionen",
            "- Die Konvention `nestedTypes` ist abgeschaltet.");
    }
}
