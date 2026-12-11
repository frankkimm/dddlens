package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DiagramNaming")
class DiagramNamingTest {

    @Test
    @DisplayName("names report and model export in English by default")
    void shouldUseDefaultNames() {
        final DiagramNaming naming = DiagramNaming.of(DddlensConfiguration.OutputConfig.defaults());

        assertThat(naming.reportFile()).isEqualTo("report.md");
        assertThat(naming.modelExportFile()).isEqualTo("model.json");
    }

    @Test
    @DisplayName("keeps the German names in the legacy scheme")
    void shouldUseLegacyNames() {
        final DiagramNaming naming = DiagramNaming.of(new DddlensConfiguration.OutputConfig(null, null, null, null,
            DiagramNaming.LEGACY_DE, null, null, null));

        assertThat(naming.reportFile()).isEqualTo("rollenbericht.md");
        assertThat(naming.modelExportFile()).isEqualTo("modell.json");
    }

    @Test
    @DisplayName("prefers a configured report name")
    void shouldPreferConfiguredReportName() {
        final DiagramNaming naming = DiagramNaming.of(new DddlensConfiguration.OutputConfig(null, null, null, null,
            null, null, null, "roles.md"));

        assertThat(naming.reportFile()).isEqualTo("roles.md");
    }

    @Test
    @DisplayName("knows the export names of all schemes, to remove exports of earlier runs")
    void shouldKnowAllModelExportNames() {
        assertThat(DiagramNaming.modelExportFileNames()).containsExactlyInAnyOrder("model.json", "modell.json");
    }

    @Test
    @DisplayName("writes the model export unless it is switched off")
    void shouldWriteModelExportByDefault() {
        assertThat(DddlensConfiguration.OutputConfig.defaults().modelExport()).isTrue();
        assertThat(new DddlensConfiguration.OutputConfig(null, null, null, null, null, null, null, null, false)
            .modelExport()).isFalse();
    }
}
