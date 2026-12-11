package de.kimmlingen.dddlens.domain.wizard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The rules of the wizard: which ways suit a project, what it proposes, and what a confirmed project needs before it
 * goes into the workspace.
 */
public final class WizardPolicy {

    /** Build command proposed for Maven projects. */
    public static final String MAVEN_BUILD = "mvn -B -q install -DskipTests";

    /** Name of the configuration file of a project. */
    public static final String CONFIG_FILE = "dddlens.yaml";

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9._\\-]+");

    /**
     * Returns the ways that suit a project, the proposed one first.
     *
     * @param facts what is known of the project
     * @return the ways; empty if the project cannot be used
     */
    public List<SourceKind> kinds(final ProjectFacts facts) {
        if (!facts.reachable()) {
            return List.of();
        }
        if (facts.remote()) {
            // reading first: building a fetched repository runs foreign code, so only on the choice of the user
            return facts.maven() ? List.of(SourceKind.FETCH_SOURCES, SourceKind.FETCH_BUILD)
                : List.of(SourceKind.FETCH_SOURCES);
        }
        final List<SourceKind> kinds = new ArrayList<>();
        // classes are known only of a project whose modules could be read, whatever builds it
        if (facts.classes()) {
            kinds.add(SourceKind.ARTIFACTS);
        }
        if (facts.maven()) {
            kinds.add(SourceKind.MAVEN_BUILD);
        }
        kinds.add(SourceKind.SOURCES);
        kinds.add(SourceKind.CUSTOM_BUILD);
        return kinds;
    }

    /**
     * Proposes the values of a project: the first suitable way, the name of the project unless it is taken, the
     * modules with sources to analyse, an existing configuration in the project.
     *
     * @param facts what is known of the project
     * @param taken names already used in the workspace or by other projects of the wizard
     * @return the proposal; {@code null} if the project cannot be used
     */
    public ProjectDraft propose(final ProjectFacts facts, final Set<String> taken) {
        final List<SourceKind> kinds = kinds(facts);
        if (kinds.isEmpty()) {
            return null;
        }
        final SourceKind kind = kinds.getFirst();
        final String name = unique(base(facts), taken);
        final List<String> analysed = facts.modules().stream().filter(ProjectFacts.Module::sources)
            .map(ProjectFacts.Module::coordinate).toList();
        final String version = facts.remote() ? facts.head() : facts.version();
        return new ProjectDraft(facts.location(), kind, name, version, kind.builds() ? MAVEN_BUILD : null, analysed,
            List.of(), facts.configFile() == null ? ConfigPlace.DOCUMENTATION : ConfigPlace.PROJECT,
            facts.configFile());
    }

    /**
     * Checks a confirmed project.
     *
     * @param draft the values of the user
     * @param facts what is known of the project
     * @param taken names already used by others
     * @return the problems, by field; empty if the project can go into the workspace
     */
    public List<Problem> check(final ProjectDraft draft, final ProjectFacts facts, final Set<String> taken) {
        final List<Problem> problems = new ArrayList<>();
        if (draft.name() == null || !NAME.matcher(draft.name()).matches() || ".".equals(draft.name())
            || "..".equals(draft.name())) {
            problems.add(new Problem("name", Problem.INVALID_NAME));
        } else if (taken.contains(draft.name().toLowerCase(Locale.ROOT))) {
            problems.add(new Problem("name", Problem.NAME_TAKEN));
        }
        if (!kinds(facts).contains(draft.kind())) {
            problems.add(new Problem("kind", Problem.KIND_NOT_POSSIBLE));
        }
        if (draft.kind().builds() && draft.buildCommand() == null) {
            problems.add(new Problem("buildCommand", Problem.BUILD_COMMAND_MISSING));
        }
        if (draft.kind().remote() && (draft.version() == null || draft.version().isBlank())) {
            problems.add(new Problem("version", Problem.STATE_MISSING));
        }
        if ((facts.maven() || !facts.modules().isEmpty()) && draft.analysed().isEmpty()) {
            problems.add(new Problem("analysed", Problem.NOTHING_ANALYSED));
        }
        final Set<String> modules = new HashSet<>(facts.modules().stream().map(ProjectFacts.Module::coordinate)
            .toList());
        if (!modules.isEmpty() && (!modules.containsAll(draft.analysed()) || !modules.containsAll(draft.classpath()))) {
            problems.add(new Problem("analysed", Problem.UNKNOWN_MODULE));
        }
        if (draft.analysed().stream().anyMatch(draft.classpath()::contains)) {
            problems.add(new Problem("classpath", Problem.MODULE_TWICE));
        }
        if (draft.configPlace() == ConfigPlace.PROJECT && (facts.remote() || draft.configFile() == null)) {
            problems.add(new Problem("configPlace", Problem.CONFIG_PLACE));
        }
        return problems;
    }

    /**
     * Checks the projects of the wizard together: their names must differ from each other.
     *
     * @param drafts the projects
     * @return names used more than once, in lower case
     */
    public Set<String> duplicates(final List<ProjectDraft> drafts) {
        final Set<String> seen = new HashSet<>();
        final Set<String> twice = new HashSet<>();
        for (final ProjectDraft draft : drafts) {
            if (draft.name() != null && !seen.add(draft.name().toLowerCase(Locale.ROOT))) {
                twice.add(draft.name().toLowerCase(Locale.ROOT));
            }
        }
        return twice;
    }

    private static String base(final ProjectFacts facts) {
        if (facts.name() != null && NAME.matcher(facts.name()).matches()) {
            return facts.name();
        }
        String location = facts.location().replace('\\', '/');
        while (location.endsWith("/")) {
            location = location.substring(0, location.length() - 1);
        }
        String last = location.substring(location.lastIndexOf('/') + 1);
        if (last.endsWith(".git")) {
            last = last.substring(0, last.length() - 4);
        }
        final String cleaned = last.replaceAll("[^A-Za-z0-9._\\-]", "-");
        return cleaned.isEmpty() || ".".equals(cleaned) || "..".equals(cleaned) ? "application" : cleaned;
    }

    private static String unique(final String name, final Set<String> taken) {
        String candidate = name;
        int number = 2;
        while (taken.contains(candidate.toLowerCase(Locale.ROOT))) {
            candidate = name + "-" + number++;
        }
        return candidate;
    }

    /**
     * A problem of a field of a project.
     *
     * @param field name of the field
     * @param code  what is wrong
     */
    public record Problem(String field, String code) {

        /** Not a valid name of an application. */
        public static final String INVALID_NAME = "INVALID_NAME";
        /** Another application has this name. */
        public static final String NAME_TAKEN = "NAME_TAKEN";
        /** The way does not suit the project. */
        public static final String KIND_NOT_POSSIBLE = "KIND_NOT_POSSIBLE";
        /** A project that is built needs a command. */
        public static final String BUILD_COMMAND_MISSING = "BUILD_COMMAND_MISSING";
        /** A repository needs a branch, tag or commit. */
        public static final String STATE_MISSING = "STATE_MISSING";
        /** At least one module must be analysed. */
        public static final String NOTHING_ANALYSED = "NOTHING_ANALYSED";
        /** A module the project does not have. */
        public static final String UNKNOWN_MODULE = "UNKNOWN_MODULE";
        /** A module both analysed and on the class path. */
        public static final String MODULE_TWICE = "MODULE_TWICE";
        /** The configuration can only lie in a local project with a file name. */
        public static final String CONFIG_PLACE = "CONFIG_PLACE";
    }
}
