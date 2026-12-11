package de.kimmlingen.dddlens.acceptance.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Enforces the hexagonal structure of dddlens across all published modules (ADR-0002).
 */
@DisplayName("Architecture of dddlens")
class ArchitectureTest {

    private static final String BASE = "de.kimmlingen.dddlens";

    /** Packages of the renderer artifacts, loaded on demand. */
    private static final String RENDERERS = BASE + ".adapter.out.renderer..";

    /** Rendering libraries: PlantUML, GraalJS and Truffle, Graphviz as WebAssembly. */
    private static final String[] RENDERING_LIBRARIES = {"net.sourceforge.plantuml..", "org.graalvm..",
        "com.oracle.truffle..", "ch.braincell.."};

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE);
    }

    static Stream<ArchRule> rules() {
        return new ArchitectureRules(BASE).all().stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rules")
    @DisplayName("dddlens follows the rule")
    void shouldFollowRule(final ArchRule rule) {
        rule.check(classes);
    }

    @Test
    @DisplayName("the rules see every layer of dddlens, so that none of them passes on an empty set")
    void shouldSeeAllLayers() {
        for (final String layer : new String[] {"domain", "application.rolemodel.port.in",
            "application.rolemodel.port.out", "application.rolemodel.usecase", "application.rolemodel.service",
            "adapter.in.maven", "adapter.out.output.export.json", "adapter.out.process", "adapter.out.git",
            "domain.export", "domain.diff", "domain.context", "domain.analysis", "bootstrap"}) {
            assertThat(classes.stream().anyMatch(type -> type.getPackageName().startsWith(BASE + "." + layer)))
                .as(layer).isTrue();
        }
    }

    @Test
    @DisplayName("the application layer is sorted by part before layer; only the shared exception and labels are not")
    void shouldPlacePartBeforeLayer() {
        final List<String> misplaced = classes.stream()
            .filter(type -> type.getPackageName().startsWith(BASE + ".application."))
            .filter(type -> !type.getPackageName().matches(java.util.regex.Pattern.quote(BASE)
                + "\\.application\\.[a-z]+\\.(model|port\\.in|port\\.out|service|usecase)(\\..*)?"))
            .filter(type -> !type.getPackageName().equals(BASE + ".application.error"))
            .filter(type -> !type.getName().startsWith(BASE + ".application.service.Labels"))
            .map(type -> type.getName()).distinct().toList();
        assertThat(misplaced).isEmpty();
    }

    @Test
    @DisplayName("the read export and the comparison are domain logic without technology")
    void shouldKeepComparisonFreeOfTechnology() {
        noClasses().that().resideInAnyPackage(BASE + ".domain.export..", BASE + ".domain.diff..")
            .should().dependOnClassesThat().resideOutsideOfPackages(BASE + ".domain..", "java..")
            .check(classes);
    }

    @Test
    @DisplayName("the parts of an application are domain logic without technology")
    void shouldKeepPartsFreeOfTechnology() {
        noClasses().that().resideInAPackage(BASE + ".domain.context..")
            .should().dependOnClassesThat().resideOutsideOfPackages(BASE + ".domain..", "java..")
            .check(classes);
    }

    @Test
    @DisplayName("the analysis (choice of profile, condensing, confidence, comparison) is domain logic without"
        + " technology")
    void shouldKeepAnalysisFreeOfTechnology() {
        noClasses().that().resideInAPackage(BASE + ".domain.analysis..")
            .should().dependOnClassesThat().resideOutsideOfPackages(BASE + ".domain..", "java..")
            .check(classes);
    }

    @Test
    @DisplayName("the architecture profiles depend only on the domain and the outbound ports")
    void shouldLetProfilesDependOnlyOnDomainAndPorts() {
        classes().that().resideInAPackage(BASE + ".adapter.out.profiles..")
            .should().onlyDependOnClassesThat().resideInAnyPackage(BASE + ".adapter.out.profiles..",
                BASE + ".domain..", BASE + ".application..port.out..", "java..")
            .allowEmptyShould(true)
            .check(classes);
    }

    @Test
    @DisplayName("only the source adapter uses the Eclipse compiler")
    void shouldKeepEclipseCompilerInSourceAdapter() {
        noClasses().that().resideOutsideOfPackage(BASE + ".adapter.out.java.sources..")
            .should().dependOnClassesThat().resideInAPackage("org.eclipse.jdt..")
            .check(classes);
    }

    @Test
    @DisplayName("the git adapter is reached only through its port, created by the composition root")
    void shouldReachGitOnlyThroughPort() {
        noClasses().that().resideOutsideOfPackages(BASE + ".adapter.out.git..", BASE + ".bootstrap..")
            .should().dependOnClassesThat().resideInAPackage(BASE + ".adapter.out.git..")
            .check(classes);
    }

    @Test
    @DisplayName("only the renderers and the reader of TypeScript know the libraries PlantUML, GraalJS and Graphviz")
    void shouldKeepRenderingLibrariesInTheRenderers() {
        // the reader of TypeScript runs the compiler of TypeScript in a sandbox of GraalJS, without rendering
        noClasses().that().resideOutsideOfPackages(RENDERERS, BASE + ".adapter.out.typescript..")
            .should().dependOnClassesThat().resideInAnyPackage(RENDERING_LIBRARIES)
            .check(classes);
    }

    @Test
    @DisplayName("the renderers depend only on domain, application and the rendering libraries")
    void shouldLetTheRenderersDependOnlyOnDomainApplicationAndLibraries() {
        final List<String> allowed = new ArrayList<>(List.of(RENDERING_LIBRARIES));
        allowed.addAll(List.of(RENDERERS, BASE + ".domain..", BASE + ".application..", "java..", "javax.xml.."));
        classes().that().resideInAPackage(RENDERERS)
            .should().onlyDependOnClassesThat().resideInAnyPackage(allowed.toArray(String[]::new))
            .allowEmptyShould(true)
            .check(classes);
    }

    @Test
    @DisplayName("no class uses the diagram generator of DomainLifeCycles; dddlens builds its domain diagrams itself")
    void shouldNotUseTheDiagramGeneratorOfDomainLifeCycles() {
        noClasses().should().dependOnClassesThat().resideInAPackage("io.domainlifecycles.plugins.diagram..")
            .check(classes);
    }

    @Test
    @DisplayName("no class rewrites diagram text: no post-processing, no conversion between formats")
    void shouldNotRewriteDiagramText() {
        noClasses().that().resideInAPackage(BASE + "..")
            .should().haveSimpleNameEndingWith("PostProcessing")
            .orShould().haveSimpleNameEndingWith("ToPlantUml")
            .orShould().haveSimpleNameEndingWith("ToNomnoml")
            .orShould().haveSimpleName("EdgeTokens")
            .orShould().haveSimpleName("NomnomlLegend")
            .check(classes);
    }
}
