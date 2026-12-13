package de.kimmlingen.dddlens.application.wizard.model;

import java.util.List;

/**
 * Requests and answers of the wizard that builds a workspace: sources, values per project, building and analysing,
 * in plain values for the interface of the browser.
 */
public final class Wizard {

    private Wizard() {
    }

    /**
     * The sources of step 1.
     *
     * @param documentation the documentation folder, where the workspace file lies
     * @param locations     project folders and Git URLs
     */
    public record Sources(String documentation, List<String> locations) {

        /**
         * Copies the list.
         *
         * @param documentation the folder
         * @param locations     {@code null} becomes empty
         */
        public Sources {
            locations = locations == null ? List.of() : List.copyOf(locations);
        }
    }

    /**
     * What the wizard found in step 1.
     *
     * @param documentation the documentation folder, absolute
     * @param exists        the folder exists; it is created when saving otherwise
     * @param writable      files can be written into it
     * @param repository    root of the Git repository it lies in; {@code null} if none
     * @param workspaceFile the workspace file there; the wizard adds to it if {@code existing}
     * @param existing      the workspace file exists
     * @param taken         names of applications already in that workspace
     * @param projects      the projects in the order of the request
     */
    public record Inspection(String documentation, boolean exists, boolean writable, String repository,
            String workspaceFile, boolean existing, List<String> taken, List<Found> projects) {
    }

    /**
     * A project as the wizard sees it.
     *
     * @param location   folder or Git URL
     * @param remote     {@code true} for a Git URL
     * @param reachable  the folder can be read or the repository answers
     * @param problem    why the project cannot be used; {@code null} if it can
     * @param maven      it is a Maven project, as far as known
     * @param modules    its modules
     * @param configFile an existing configuration relative to the project; {@code null} if none
     * @param kinds      the ways that suit it, the proposed first
     * @param proposal   the proposed values; {@code null} if the project cannot be used
     * @param frontend   the proposed entry of a frontend; {@code null} if the project is no frontend
     * @param deployment the proposed source of deliveries; {@code null} if the project holds no definitions or charts
     */
    public record Found(String location, boolean remote, boolean reachable, String problem, boolean maven,
            List<Module> modules, String configFile, List<Kind> kinds, Project proposal, FrontendEntry frontend,
            DeploymentEntry deployment) {

        /**
         * A found folder without deliveries.
         *
         * @param location   as entered
         * @param remote     an address of a repository
         * @param reachable  the folder or repository can be read
         * @param problem    why it cannot be used; {@code null} if it can
         * @param maven      a Maven project
         * @param modules    its modules
         * @param configFile an existing configuration; {@code null} if none
         * @param kinds      the ways that suit it
         * @param proposal   the proposed values; {@code null} if it cannot be used
         * @param frontend   the proposed entry of a frontend; {@code null} if none
         */
        public Found(final String location, final boolean remote, final boolean reachable, final String problem,
                final boolean maven, final List<Module> modules, final String configFile, final List<Kind> kinds,
                final Project proposal, final FrontendEntry frontend) {
            this(location, remote, reachable, problem, maven, modules, configFile, kinds, proposal, frontend, null);
        }
    }

    /**
     * A source of deliveries to write into the workspace, under {@code deployments.sources}.
     *
     * @param location   the project folder it was found in
     * @param repository the folder relative to the documentation folder, as the workspace file names it
     * @param ref        the state to read, {@code HEAD} for the one checked out
     * @param paths      the folders with definitions of deliveries; empty with charts
     * @param charts     the charts delivered without a definition; empty with definitions
     */
    public record DeploymentEntry(String location, String repository, String ref, List<String> paths,
            List<ChartEntry> charts) {

        /**
         * Copies the lists.
         *
         * @param location   the folder
         * @param repository the repository
         * @param ref        the state
         * @param paths      {@code null} becomes empty
         * @param charts     {@code null} becomes empty
         */
        public DeploymentEntry {
            paths = paths == null ? List.of() : List.copyOf(paths);
            charts = charts == null ? List.of() : List.copyOf(charts);
        }
    }

    /**
     * A chart of a source of deliveries.
     *
     * @param path         its folder in the repository
     * @param environments the environments, each with its files of values
     */
    public record ChartEntry(String path, List<EnvironmentEntry> environments) {

        /**
         * Copies the list.
         *
         * @param path         the folder
         * @param environments {@code null} becomes empty
         */
        public ChartEntry {
            environments = environments == null ? List.of() : List.copyOf(environments);
        }
    }

    /**
     * An environment of a chart.
     *
     * @param name   the name of the environment
     * @param values the files of values in the order Helm applies them
     */
    public record EnvironmentEntry(String name, List<String> values) {

        /**
         * Copies the list.
         *
         * @param name   the name
         * @param values {@code null} becomes empty
         */
        public EnvironmentEntry {
            values = values == null ? List.of() : List.copyOf(values);
        }
    }

    /**
     * A frontend to write into the workspace.
     *
     * @param location  its project folder
     * @param name      its name in the workspace
     * @param framework the framework recognised, e.g. {@code angular}
     * @param apis      the descriptions of the interfaces it calls, relative to its project
     * @param prefixes  which application serves which prefix of its addresses
     */
    public record FrontendEntry(String location, String name, String framework, List<String> apis,
            List<Prefix> prefixes) {

        /**
         * Copies the lists.
         *
         * @param location  the folder
         * @param name      the name
         * @param framework any
         * @param apis      {@code null} becomes empty
         * @param prefixes  {@code null} becomes empty
         */
        public FrontendEntry {
            apis = apis == null ? List.of() : List.copyOf(apis);
            prefixes = prefixes == null ? List.of() : List.copyOf(prefixes);
        }
    }

    /**
     * A prefix of the addresses of a frontend.
     *
     * @param prefix      the prefix, e.g. {@code /api/orders}
     * @param application the application that serves it; {@code null} if not known yet
     * @param rewrite     what the prefix becomes on the way to the application; {@code null} if it is kept
     * @param target      the target of the proxy it was found in, for the choice of the user; may be {@code null}
     */
    public record Prefix(String prefix, String application, String rewrite, String target) {
    }

    /**
     * A module of a project.
     *
     * @param coordinate {@code groupId:artifactId}
     * @param sources    it has Java sources
     * @param packaging  packaging
     */
    public record Module(String coordinate, boolean sources, String packaging) {
    }

    /**
     * A way to get the types of a project.
     *
     * @param kind        e.g. {@code MAVEN_BUILD}
     * @param reliability {@code HIGH} from classes, {@code MEDIUM} from source text
     * @param builds      a build command runs
     */
    public record Kind(String kind, String reliability, boolean builds) {
    }

    /**
     * The values of a project, proposed or confirmed by the user.
     *
     * @param location     folder or Git URL
     * @param kind         the way
     * @param name         name in the workspace
     * @param version      version; for a repository the branch, tag or commit
     * @param buildCommand build command; {@code null} without build
     * @param analysed     modules analysed
     * @param classpath    further modules for the class path
     * @param configPlace  {@code DOCUMENTATION} or {@code PROJECT}
     * @param configFile   for {@code PROJECT} the path relative to the project
     */
    public record Project(String location, String kind, String name, String version, String buildCommand,
            List<String> analysed, List<String> classpath, String configPlace, String configFile) {
    }

    /**
     * Step 2 done: the projects to write into the workspace.
     *
     * @param documentation    the documentation folder
     * @param projects         the confirmed projects
     * @param createRepository create a Git repository in the documentation folder; only on the choice of the user
     * @param replace          names of applications this wizard added before and the projects now correct
     * @param frontends        the confirmed frontends
     * @param deployments      the confirmed sources of deliveries
     */
    public record Save(String documentation, List<Project> projects, boolean createRepository,
            List<String> replace, List<FrontendEntry> frontends, List<DeploymentEntry> deployments) {

        /**
         * Copies the list.
         *
         * @param documentation the folder
         * @param projects      {@code null} becomes empty
         * @param createRepository any
         * @param replace       {@code null} becomes empty
         * @param frontends     {@code null} becomes empty
         * @param deployments   {@code null} becomes empty
         */
        public Save {
            projects = projects == null ? List.of() : List.copyOf(projects);
            replace = replace == null ? List.of() : List.copyOf(replace);
            frontends = frontends == null ? List.of() : List.copyOf(frontends);
            deployments = deployments == null ? List.of() : List.copyOf(deployments);
        }

        /**
         * Creates a save without frontends.
         *
         * @param documentation    the folder
         * @param projects         the projects
         * @param createRepository create a repository
         * @param replace          applications replaced
         */
        public Save(final String documentation, final List<Project> projects, final boolean createRepository,
                final List<String> replace) {
            this(documentation, projects, createRepository, replace, null, null);
        }
    }

    /**
     * The answer to saving: the workspace file, or the problems that kept the wizard from writing anything.
     *
     * @param workspaceFile the workspace file; {@code null} if nothing was written
     * @param applications  names of the applications added
     * @param problems      problems by project and field; empty if written
     * @param repository    a Git repository was created
     */
    public record Saved(String workspaceFile, List<String> applications, List<Problem> problems,
            boolean repository) {
    }

    /**
     * A problem of a field of a project.
     *
     * @param location the project
     * @param field    the field, e.g. {@code name}
     * @param code     what is wrong, e.g. {@code NAME_TAKEN}
     */
    public record Problem(String location, String field, String code) {
    }

    /**
     * The result of trying a build command.
     *
     * @param success  it ended with exit code 0 in time
     * @param exitCode exit code; -1 if it did not end
     * @param timedOut it was stopped after its time limit
     * @param seconds  how long it took
     * @param tail     its last lines of output
     */
    public record BuildTest(boolean success, int exitCode, boolean timedOut, long seconds, List<String> tail) {
    }

    /**
     * Step 3 for one project: built or fetched, analysed without configuration, configuration written.
     *
     * @param application  name of the application
     * @param success      the configuration is written
     * @param stage        where it failed, e.g. {@code BUILD}; {@code null} on success
     * @param failure      why it failed; {@code null} on success
     * @param tail         last lines of a failed build
     * @param profile      the profile chosen
     * @param forced       the profile was given by the user
     * @param assessments  how well each profile fits, best first
     * @param scopeTypes   types in scope
     * @param openTypes    types in scope without role
     * @param configFile   where the configuration lies
     * @param report       the report of the analysis; {@code null} if none
     */
    public record Analysis(String application, boolean success, String stage, String failure, List<String> tail,
            String profile, boolean forced, List<Assessment> assessments, int scopeTypes, int openTypes,
            String configFile, String report) {
    }

    /**
     * How well a profile fits.
     *
     * @param profile  name
     * @param coverage share of the types it explains, 0 to 1
     */
    public record Assessment(String profile, double coverage) {
    }
}
