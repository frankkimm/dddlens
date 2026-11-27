package de.kimmlingen.dddlens.acceptance.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Counter-check of the architecture rules: every rule must detect the example that breaks it, and no rule may
 * reject the example that follows all of them. Without this check a rule could pass because it matches nothing.
 */
@DisplayName("Architecture rules")
class ArchitectureRulesTest {

    private static final String FIXTURES = "de.kimmlingen.dddlens.acceptance.fixture";

    private static final JavaClasses OK = new ClassFileImporter().importPackages(FIXTURES + ".ok");

    private static final JavaClasses BAD = new ClassFileImporter().importPackages(FIXTURES + ".bad");

    private static final ArchitectureRules OK_RULES = new ArchitectureRules(FIXTURES + ".ok");

    private static final ArchitectureRules BAD_RULES = new ArchitectureRules(FIXTURES + ".bad");

    static Stream<ArchRule> rulesOfValidExample() {
        return OK_RULES.all().stream();
    }

    static Stream<Arguments> rulesWithOffender() {
        return Stream.of(
            Arguments.of(BAD_RULES.domainDependsOnlyOnJdk(), "DomainUsingService"),
            Arguments.of(BAD_RULES.applicationIsFreeOfAdapters(), "ServiceUsingAdapter"),
            Arguments.of(BAD_RULES.adaptersAreIndependent(), "OtherAdapter"),
            Arguments.of(BAD_RULES.useCasesHaveSingleExecuteMethod(), "TwoMethodsUseCase"),
            Arguments.of(BAD_RULES.handlersResideInUsecase(), "MisplacedHandler"),
            Arguments.of(BAD_RULES.outboundPortsAreInterfaces(), "ConcretePort"),
            Arguments.of(BAD_RULES.adaptersResideInAdapterPackages(), "MisplacedAdapter"),
            Arguments.of(BAD_RULES.handlersAreIndependent(), "ChainingHandler"),
            Arguments.of(BAD_RULES.servicesDoNotDependOnUseCases(), "ServiceUsingHandler"),
            Arguments.of(BAD_RULES.primaryAdaptersCallOnlyUseCases(), "EntryUsingService"),
            Arguments.of(BAD_RULES.onlyCompositionRootCreatesHandlers(), "EntryCreatingHandler"),
            Arguments.of(BAD_RULES.compositionRootIsUsedOnlyByPrimaryAdapters(), "ServiceUsingWiring"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rulesOfValidExample")
    @DisplayName("accepts the example that follows all rules")
    void shouldAcceptValidExample(final ArchRule rule) {
        rule.check(OK);
    }

    @ParameterizedTest(name = "{0} detects {1}")
    @MethodSource("rulesWithOffender")
    @DisplayName("detects the example that breaks the rule")
    void shouldDetectViolation(final ArchRule rule, final String offender) {
        assertThatThrownBy(() -> rule.check(BAD)).isInstanceOf(AssertionError.class).hasMessageContaining(offender);
    }

    @Test
    @DisplayName("has a counter-example for every rule")
    void shouldCoverAllRules() {
        assertThat(rulesWithOffender()).hasSameSizeAs(BAD_RULES.all());
    }

    @Test
    @DisplayName("a handler may depend on the use case it implements, but reports a chained handler and use case")
    void shouldNameBothDependenciesOfChainingHandler() {
        assertThatThrownBy(() -> BAD_RULES.handlersAreIndependent().check(BAD))
            .hasMessageContaining("ChainingHandler depends on " + FIXTURES + ".bad.application.port.in.DoUseCase")
            .hasMessageContaining("ChainingHandler depends on " + FIXTURES + ".bad.application.usecase.DoHandler")
            .message().doesNotContain("DoHandler depends on");
    }
}
