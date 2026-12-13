package de.kimmlingen.dddlens.acceptance.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps the technologies apart: the core of dddlens names no technology, and every technology of the
 * language Java lives in a package of its own that depends on no other technology.
 */
@DisplayName("Technologies of dddlens")
class TechnologyArchitectureTest {

    private static final String BASE = "de.kimmlingen.dddlens";

    private static final String JAVA = BASE + ".adapter.out.java";

    /** Packages of the technologies of the language Java, each an extension of its own. */
    static final List<String> TECHNOLOGIES = List.of("domainlifecycles", "feign", "javalin", "jaxrs", "jms",
        "jmolecules", "jpa", "kafka", "libraries", "mapstruct", "microprofile", "mybatis", "processpattern", "quarkus",
        "rabbitmq", "spring", "spring.data", "spring.web", "zeebe");

    private static final String OUTPUT = BASE + ".adapter.out.output";

    /** Packages of the output formats, each standing alone and an extension of its own. */
    static final List<String> FORMATS = List.of("export.json", "page.markdown", "page.asciidoc", "page.html");

    /** Names of technologies, as package prefixes in binary and internal form; none of them may occur in the core. */
    static final List<String> TECHNOLOGY_NAMES = List.of("org.springframework", "org/springframework", "jakarta.",
        "jakarta/", "javax.persistence", "javax/persistence", "javax.ws", "javax/ws", "javax.ejb", "javax.inject",
        "javax.enterprise", "io.quarkus", "io/quarkus", "org.apache.kafka", "org/apache/kafka",
        "org.eclipse.microprofile", "org/eclipse/microprofile", "org.mapstruct", "org/mapstruct", "org.apache.ibatis",
        "org/apache/ibatis", "org.jmolecules", "io.domainlifecycles", "io/domainlifecycles", "com.rabbitmq",
        "io.javalin", "io/javalin", "org.graalvm", "org/graalvm", "@angular", "@ngrx",
        "org.hibernate", "org/hibernate", "picocli", "com.fasterxml.jackson", "io.micronaut",
        "io.camunda", "io/camunda", "Helm", "helm.sh", "com.marcnuri", "Kubernetes", "kubernetes", "k8s", "argoproj",
        "Argo CD", "ArgoCD", "Istio", "istio", "OpenShift", "openshift", "Backstage", "backstage", "VirtualService",
        "Ingress");

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(BASE);
    }

    @Test
    @DisplayName("domain, application and architecture profiles name no technology, not even as text")
    void shouldKeepTheCoreFreeOfTechnologyNames() {
        final List<String> found = new ArrayList<>();
        for (final JavaClass type : classes) {
            final String name = type.getPackageName();
            if (!name.startsWith(BASE + ".domain") && !name.startsWith(BASE + ".application")
                && !name.startsWith(BASE + ".adapter.out.profiles")) {
                continue;
            }
            final String content = classFile(type);
            TECHNOLOGY_NAMES.stream().filter(content::contains)
                .forEach(technology -> found.add(type.getName() + " names " + technology));
        }
        assertThat(found).isEmpty();
    }

    @Test
    @DisplayName("the core sees classes in every package it checks, so that the check does not pass on nothing")
    void shouldSeeTheCore() {
        for (final String layer : List.of(".domain.module", ".application.rolemodel.service", ".adapter.out.profiles")) {
            assertThat(classes.stream().anyMatch(type -> type.getPackageName().startsWith(BASE + layer))).as(layer)
                .isTrue();
        }
    }

    @Test
    @DisplayName("every technology depends on no other technology and not on the inside of the language")
    void shouldKeepTechnologiesApart() {
        for (final String technology : TECHNOLOGIES) {
            final String own = JAVA + "." + technology;
            final List<String> others = TECHNOLOGIES.stream().filter(other -> !other.equals(technology))
                .map(other -> JAVA + "." + other).toList();
            noClasses().that().resideInAPackage(own).should().dependOnClassesThat().resideInAnyPackage(
                others.toArray(String[]::new)).because("technology " + technology + " stands alone")
                .check(classes);
            noClasses().that().resideInAPackage(own).should().dependOnClassesThat()
                .resideInAPackage(JAVA + ".adaptermodel..").because("technologies use the Java API only")
                .check(classes);
        }
    }

    @Test
    @DisplayName("every output format depends on no other format and not on the composition of the outputs")
    void shouldKeepOutputFormatsApart() {
        for (final String format : FORMATS) {
            final String own = OUTPUT + "." + format + "..";
            final List<String> others = FORMATS.stream().filter(other -> !other.equals(format))
                .map(other -> OUTPUT + "." + other + "..").toList();
            noClasses().that().resideInAPackage(own).should().dependOnClassesThat().resideInAnyPackage(
                others.toArray(String[]::new)).because("format " + format + " stands alone").check(classes);
        }
        noClasses().that().resideInAPackage(OUTPUT + "..").should().dependOnClassesThat()
            .resideInAPackage(BASE + ".adapter.out.render..").because("the outputs know nothing of their composition")
            .check(classes);
        for (final String format : FORMATS) {
            assertThat(classes.stream().anyMatch(type -> type.getPackageName().equals(OUTPUT + "." + format)))
                .as(format).isTrue();
        }
    }

    @Test
    @DisplayName("the Java API depends on no technology and not on the inside of the language")
    void shouldKeepTheJavaApiOpen() {
        classes().that().resideInAPackage(JAVA + ".api").should().onlyDependOnClassesThat().resideInAnyPackage(
            JAVA + ".api", BASE + ".domain..", BASE + ".spi..", BASE + ".application..", "java..").check(classes);
    }

    @Test
    @DisplayName("every technology package holds classes, so that the checks above do not pass on nothing")
    void shouldSeeAllTechnologies() {
        for (final String technology : TECHNOLOGIES) {
            assertThat(classes.stream().anyMatch(type -> type.getPackageName().equals(JAVA + "." + technology)))
                .as(technology).isTrue();
        }
    }

    private static String classFile(final JavaClass type) {
        final URI uri = type.getSource().orElseThrow().getUri();
        try (InputStream in = uri.toURL().openStream()) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (final IOException e) {
            throw new UncheckedIOException("cannot read " + uri, e);
        }
    }
}
