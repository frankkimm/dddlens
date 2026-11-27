package de.kimmlingen.dddlens.adapter.out.render.module;

import de.kimmlingen.dddlens.adapter.out.render.picture.PlantUmlWriter;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.module.ModuleDependency;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ModuleDiagramAdapter")
class ModuleDiagramAdapterTest {

    @Test
    @DisplayName("writes every module in its layer to PlantUML, also without libraries and with hyphens")
    void shouldWriteEveryModuleInItsLayer() {
        final ModuleFacts facts = new ModuleFacts(List.of(
            new ModuleInfo("shop-domain", "com.example:shop-domain", true, List.of(), ModuleLayer.DOMAIN, false, null),
            new ModuleInfo("shop-application", "com.example:shop-application", true, List.of(),
                ModuleLayer.APPLICATION, false, null),
            new ModuleInfo("shop-api", "com.example:shop-api", false, null, null, false, null)),
            List.of(new ModuleDependency("shop-application", "shop-domain", "compile",
                ModuleDependency.Assessment.OK), new ModuleDependency("shop-application", "shop-api", "compile",
                    ModuleDependency.Assessment.NOT_ASSESSED)), null, null);

        final String text = new PlantUmlWriter().write(ModuleDiagramAdapter.picture(facts, Labels.of("en")));

        assertThat(text).contains("""
            package "Application" as F_Application <<Layer>> {
              class "shop-application" as C_Application__shop_application <<Module>>
            }
            """, """
            package "Domain" as F_Domain <<Layer>> {
              class "shop-domain" as C_Domain__shop_domain <<Module>>
            }
            """, "class \"shop-api\" as ", "C_Application__shop_application --> C_Domain__shop_domain\n");
        assertThat(text).doesNotContain("C_shop_domain", "C_shop_application");
    }
}
