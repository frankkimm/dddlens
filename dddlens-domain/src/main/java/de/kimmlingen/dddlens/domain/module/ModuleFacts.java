package de.kimmlingen.dddlens.domain.module;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The Maven modules of an application with their dependencies, the findings of their check, the modules that could
 * be parts of their own and how the modules are cut.
 *
 * @param modules       the modules, sorted by name
 * @param dependencies  the dependencies between the modules, sorted
 * @param violations    what the check found, sorted
 * @param possibleParts modules with types of domain, application and adapters, a cut by subject rather than by layer
 * @param cut           whether the modules are cut by subject, and their subjects
 */
public record ModuleFacts(List<ModuleInfo> modules, List<ModuleDependency> dependencies,
        List<ModuleViolation> violations, List<String> possibleParts, ModuleCut cut) {

    /** No modules: an application without Maven structure or with one module. */
    public static final ModuleFacts NONE = new ModuleFacts(null, null, null, null);

    /**
     * Sorts and copies the lists.
     *
     * @param modules       modules or {@code null}
     * @param dependencies  dependencies or {@code null}
     * @param violations    findings or {@code null}
     * @param possibleParts possible parts or {@code null}
     * @param cut           cut or {@code null} for a cut by layer
     */
    public ModuleFacts {
        modules = modules == null ? List.of() : modules.stream().sorted(Comparator.comparing(ModuleInfo::name))
            .toList();
        dependencies = dependencies == null ? List.of() : dependencies.stream().sorted().toList();
        violations = violations == null ? List.of() : violations.stream().sorted().toList();
        possibleParts = possibleParts == null ? List.of() : possibleParts.stream().sorted().toList();
        cut = cut == null ? ModuleCut.NONE : cut;
    }

    /**
     * Creates the facts of modules cut by layer.
     *
     * @param modules       modules or {@code null}
     * @param dependencies  dependencies or {@code null}
     * @param violations    findings or {@code null}
     * @param possibleParts possible parts or {@code null}
     */
    public ModuleFacts(final List<ModuleInfo> modules, final List<ModuleDependency> dependencies,
            final List<ModuleViolation> violations, final List<String> possibleParts) {
        this(modules, dependencies, violations, possibleParts, null);
    }

    /**
     * Tells whether there are modules to show and check: at least two analysed modules.
     *
     * @return {@code true} with at least two analysed modules
     */
    public boolean active() {
        return modules.stream().filter(ModuleInfo::analysed).count() >= 2;
    }

    /**
     * Finds a module by its name.
     *
     * @param name the name
     * @return the module, empty if unknown
     */
    public Optional<ModuleInfo> module(final String name) {
        return modules.stream().filter(module -> module.name().equals(name)).findFirst();
    }

    /**
     * Returns these facts with other modules.
     *
     * @param newModules the modules
     * @return the facts
     */
    public ModuleFacts withModules(final List<ModuleInfo> newModules) {
        return new ModuleFacts(newModules, dependencies, violations, possibleParts, cut);
    }

    /**
     * Returns these facts with the cut of the modules.
     *
     * @param found the cut
     * @return the facts
     */
    public ModuleFacts withCut(final ModuleCut found) {
        return new ModuleFacts(modules, dependencies, violations, possibleParts, found);
    }

    /**
     * Returns these facts with the results of the check.
     *
     * @param assessed       the dependencies with their assessment
     * @param found          the findings
     * @param partCandidates the possible parts
     * @return the facts
     */
    public ModuleFacts checked(final List<ModuleDependency> assessed, final List<ModuleViolation> found,
            final List<String> partCandidates) {
        return new ModuleFacts(modules, assessed, found, partCandidates, cut);
    }
}
