package de.kimmlingen.dddlens.adapter.in.web;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The web UI is a primary adapter: it reaches the application through the use cases of {@code port.in} and their
 * values only; services, handlers, outbound ports and outbound adapters stay behind the composition root.
 */
@DisplayName("Architecture of the web adapter")
class WebAdapterArchitectureTest {

    private static final String BASE = "de.kimmlingen.dddlens";

    private final JavaClasses classes = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages(BASE + ".adapter.in.web");

    @Test
    @DisplayName("uses no services, handlers, outbound ports or outbound adapters")
    void shouldReachTheApplicationThroughUseCasesOnly() {
        assertThat(classes).isNotEmpty();
        noClasses().that().resideInAPackage(BASE + ".adapter.in.web..")
            .should().dependOnClassesThat().resideInAnyPackage(BASE + ".application..service..",
                BASE + ".application..usecase..", BASE + ".application..port.out..", BASE + ".adapter.out..")
            .check(classes);
    }
}
