package de.kimmlingen.dddlens.acceptance.architecture;

import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.properties.HasOwner;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.List;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * The architecture rules of a hexagonal code base below one base package: {@code domain}, {@code application} with
 * {@code port.in}, {@code port.out}, {@code usecase} and {@code service}, adapters below {@code adapter.in.<name>} and
 * {@code adapter.out.<name>}, and the composition root in {@code bootstrap}.
 *
 * <p>The rules take the base package as parameter, so that they can be checked against the production code and
 * against small examples that break exactly one rule.
 */
public final class ArchitectureRules {

    private final String domain;
    private final String application;
    private final String portIn;
    private final String portOut;
    private final String usecase;
    private final String service;
    private final String adapter;
    private final String adapterIn;
    private final String adapterOut;
    private final String bootstrap;
    private final String adapterSlices;

    /**
     * Creates the rules for a code base.
     *
     * @param basePackage base package of the code base
     */
    public ArchitectureRules(final String basePackage) {
        this.domain = basePackage + ".domain..";
        this.application = basePackage + ".application..";
        this.portIn = basePackage + ".application.port.in..";
        this.portOut = basePackage + ".application.port.out..";
        this.usecase = basePackage + ".application.usecase..";
        this.service = basePackage + ".application.service..";
        this.adapter = basePackage + ".adapter..";
        this.adapterIn = basePackage + ".adapter.in..";
        this.adapterOut = basePackage + ".adapter.out..";
        this.bootstrap = basePackage + ".bootstrap..";
        this.adapterSlices = basePackage + ".adapter.(*).(*)..";
    }

    /**
     * Returns all rules.
     *
     * @return the rules
     */
    public List<ArchRule> all() {
        return List.of(domainDependsOnlyOnJdk(), applicationIsFreeOfAdapters(), adaptersAreIndependent(),
            useCasesHaveSingleExecuteMethod(), handlersResideInUsecase(), outboundPortsAreInterfaces(),
            adaptersResideInAdapterPackages(), handlersAreIndependent(), servicesDoNotDependOnUseCases(),
            primaryAdaptersCallOnlyUseCases(), onlyCompositionRootCreatesHandlers(),
            compositionRootIsUsedOnlyByPrimaryAdapters());
    }

    /**
     * The domain depends only on the JDK.
     *
     * @return the rule
     */
    public ArchRule domainDependsOnlyOnJdk() {
        return classes().that().resideInAPackage(domain)
            .should().onlyDependOnClassesThat().resideInAnyPackage(domain, "java..")
            .as("domain depends only on the JDK").allowEmptyShould(true);
    }

    /**
     * The application depends neither on adapters nor on the composition root.
     *
     * @return the rule
     */
    public ArchRule applicationIsFreeOfAdapters() {
        return noClasses().that().resideInAPackage(application)
            .should().dependOnClassesThat().resideInAnyPackage(adapter, bootstrap)
            .as("application does not depend on adapters or the composition root").allowEmptyShould(true);
    }

    /**
     * Adapters do not depend on each other; every package {@code adapter.<direction>.<name>} is one adapter.
     *
     * @return the rule
     */
    public ArchRule adaptersAreIndependent() {
        return slices().matching(adapterSlices).should().notDependOnEachOther()
            .as("adapters do not depend on each other").allowEmptyShould(true);
    }

    /**
     * Use cases are interfaces in {@code port.in} with exactly one method {@code execute}.
     *
     * @return the rule
     */
    public ArchRule useCasesHaveSingleExecuteMethod() {
        return classes().that().haveSimpleNameEndingWith("UseCase").and().areTopLevelClasses()
            .should().beInterfaces()
            .andShould().resideInAPackage(portIn)
            .andShould(haveSingleExecuteMethod())
            .as("use cases are interfaces in port.in with exactly one method execute").allowEmptyShould(true);
    }

    /**
     * Handlers reside in {@code usecase}.
     *
     * @return the rule
     */
    public ArchRule handlersResideInUsecase() {
        return classes().that().haveSimpleNameEndingWith("Handler").and().resideInAPackage(application)
            .should().resideInAPackage(usecase)
            .as("handlers reside in usecase").allowEmptyShould(true);
    }

    /**
     * Outbound ports are interfaces in {@code port.out}.
     *
     * @return the rule
     */
    public ArchRule outboundPortsAreInterfaces() {
        return classes().that().haveSimpleNameEndingWith("Port").and().resideInAPackage(application)
            .should().beInterfaces()
            .andShould().resideInAPackage(portOut)
            .as("outbound ports are interfaces in port.out").allowEmptyShould(true);
    }

    /**
     * Classes named {@code *Adapter} reside in an adapter package.
     *
     * @return the rule
     */
    public ArchRule adaptersResideInAdapterPackages() {
        return classes().that().haveSimpleNameEndingWith("Adapter").and().areNotInterfaces()
            .should().resideInAPackage(adapter)
            .as("port implementations are adapters in adapter packages").allowEmptyShould(true);
    }

    /**
     * A handler depends on no other handler and on no use case but the one it implements.
     *
     * @return the rule
     */
    public ArchRule handlersAreIndependent() {
        return classes().that().resideInAPackage(usecase)
            .should(dependOnNoOtherHandlerOrUseCase())
            .as("handlers depend on no other handler and no other use case").allowEmptyShould(true);
    }

    /**
     * Services depend neither on handlers nor on inbound ports.
     *
     * @return the rule
     */
    public ArchRule servicesDoNotDependOnUseCases() {
        return noClasses().that().resideInAPackage(service)
            .should().dependOnClassesThat().resideInAnyPackage(usecase, portIn)
            .as("services do not depend on handlers or inbound ports").allowEmptyShould(true);
    }

    /**
     * Primary adapters call use cases only: no handler, service, outbound port or secondary adapter.
     *
     * @return the rule
     */
    public ArchRule primaryAdaptersCallOnlyUseCases() {
        return noClasses().that().resideInAPackage(adapterIn)
            .should().dependOnClassesThat().resideInAnyPackage(usecase, service, portOut, adapterOut)
            .as("primary adapters use only inbound ports, not handlers, services, outbound ports or secondary"
                + " adapters").allowEmptyShould(true);
    }

    /**
     * Only the composition root creates handlers.
     *
     * @return the rule
     */
    public ArchRule onlyCompositionRootCreatesHandlers() {
        return noClasses().that().resideOutsideOfPackage(bootstrap)
            .should().callConstructorWhere(JavaCall.Predicates.target(
                HasOwner.Predicates.With.<JavaClass>owner(resideInAPackage(usecase))))
            .as("only the composition root creates handlers").allowEmptyShould(true);
    }

    /**
     * Only primary adapters use the composition root.
     *
     * @return the rule
     */
    public ArchRule compositionRootIsUsedOnlyByPrimaryAdapters() {
        return noClasses().that().resideOutsideOfPackages(bootstrap, adapterIn)
            .should().dependOnClassesThat().resideInAPackage(bootstrap)
            .as("only primary adapters use the composition root").allowEmptyShould(true);
    }

    private ArchCondition<JavaClass> dependOnNoOtherHandlerOrUseCase() {
        return new ArchCondition<>("depend on no other handler and no other use case") {

            @Override
            public void check(final JavaClass item, final ConditionEvents events) {
                item.getDirectDependenciesFromSelf().stream()
                    .map(dependency -> dependency.getTargetClass())
                    .filter(target -> !target.equals(item) && !target.getName().startsWith(item.getName() + "$"))
                    .filter(target -> target.getPackageName().startsWith(prefix(usecase))
                        || target.getSimpleName().endsWith("UseCase") && !item.isAssignableTo(target.getName()))
                    .map(JavaClass::getName).distinct().sorted()
                    .forEach(target -> events.add(SimpleConditionEvent.violated(item,
                        item.getName() + " depends on " + target)));
            }
        };
    }

    private static String prefix(final String packagePattern) {
        return packagePattern.substring(0, packagePattern.length() - 2);
    }

    private static ArchCondition<JavaClass> haveSingleExecuteMethod() {
        return new ArchCondition<>("have exactly one method named execute") {

            @Override
            public void check(final JavaClass item, final ConditionEvents events) {
                final var methods = item.getMethods().stream()
                    .filter(method -> method.getOwner().equals(item))
                    .toList();
                final boolean valid = methods.size() == 1 && "execute".equals(methods.getFirst().getName());
                if (!valid) {
                    events.add(SimpleConditionEvent.violated(item,
                        item.getName() + " must declare exactly one method named execute"));
                }
            }
        };
    }
}
