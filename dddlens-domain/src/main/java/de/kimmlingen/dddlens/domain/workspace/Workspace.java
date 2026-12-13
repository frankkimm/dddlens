package de.kimmlingen.dddlens.domain.workspace;

import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.documentation.DocumentationSettings;
import de.kimmlingen.dddlens.domain.system.DeclaredRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Applications documented together, described in a workspace file in a documentation folder, together with the
 * external systems and declared relationships of the system they form.
 *
 * @param file            absolute workspace file
 * @param applications    applications in the order of the file
 * @param system          settings of the system overview
 * @param externalSystems external systems in the order of the file
 * @param relations       declared relationships in the order of the file
 * @param checkouts       absolute folder for fetched repositories
 * @param documentation   settings of the documentation pages
 * @param ui              settings of the web UI
 * @param frontends       frontends in the order of the file
 * @param contracts       contracts of the applications, only for applications that declare some
 * @param deployment      deliveries, catalogue files and per application the images and charts that belong to it
 */
public record Workspace(Path file, List<Application> applications, SystemSettings system,
        List<ExternalSystem> externalSystems, List<DeclaredRelation> relations, Path checkouts,
        DocumentationSettings documentation, UiSettings ui, List<Frontend> frontends,
        List<ApplicationContracts> contracts, DeploymentSettings deployment) {

    /** Default folder for fetched repositories, relative to the folder of the workspace file. */
    public static final Path DEFAULT_CHECKOUTS = Path.of(".dddlens", "repositories");

    /**
     * Validates the components.
     *
     * @param file            absolute workspace file
     * @param applications    at least one application
     * @param system          settings; {@code null} becomes the defaults
     * @param externalSystems external systems; {@code null} becomes empty
     * @param relations       relationships; {@code null} becomes empty
     * @param checkouts       folder for fetched repositories; {@code null} becomes {@link #DEFAULT_CHECKOUTS} next
     *                        to the file, a relative folder is resolved against the folder of the file
     * @param documentation   settings of the pages; {@code null} becomes {@link DocumentationSettings#off()}
     * @param ui              settings of the web UI; {@code null} becomes {@link UiSettings#DEFAULT}
     * @param frontends       frontends; {@code null} becomes empty
     * @param contracts       contracts; {@code null} becomes empty, entries without content are left out
     * @param deployment      deliveries; {@code null} becomes {@link DeploymentSettings#NONE}
     */
    public Workspace {
        Objects.requireNonNull(file, "file");
        if (!file.isAbsolute()) {
            throw new IllegalArgumentException("workspace file must be absolute: " + file);
        }
        checkouts = file.normalize().getParent().resolve(checkouts == null ? DEFAULT_CHECKOUTS : checkouts)
            .normalize();
        file = file.normalize();
        if (applications == null || applications.isEmpty()) {
            throw new IllegalArgumentException("a workspace needs at least one application");
        }
        applications = List.copyOf(applications);
        system = system == null ? SystemSettings.defaults(file.getParent()) : system;
        externalSystems = externalSystems == null ? List.of() : List.copyOf(externalSystems);
        relations = relations == null ? List.of() : List.copyOf(relations);
        documentation = documentation == null ? DocumentationSettings.off() : documentation;
        ui = ui == null ? UiSettings.DEFAULT : ui;
        frontends = frontends == null ? List.of() : List.copyOf(frontends);
        contracts = contracts == null ? List.of()
            : contracts.stream().filter(entry -> !entry.isEmpty()).toList();
        deployment = deployment == null ? DeploymentSettings.NONE : deployment;
    }

    /**
     * Creates a workspace without deliveries.
     *
     * @param file            see the components
     * @param applications    see the components
     * @param system          see the components
     * @param externalSystems see the components
     * @param relations       see the components
     * @param checkouts       see the components
     * @param documentation   see the components
     * @param ui              see the components
     * @param frontends       see the components
     * @param contracts       see the components
     */
    public Workspace(final Path file, final List<Application> applications, final SystemSettings system,
            final List<ExternalSystem> externalSystems, final List<DeclaredRelation> relations,
            final Path checkouts, final DocumentationSettings documentation, final UiSettings ui,
            final List<Frontend> frontends, final List<ApplicationContracts> contracts) {
        this(file, applications, system, externalSystems, relations, checkouts, documentation, ui, frontends,
            contracts, null);
    }

    /**
     * Returns the workspace with other settings of deliveries.
     *
     * @param settings the settings
     * @return the workspace
     */
    public Workspace withDeployment(final DeploymentSettings settings) {
        return new Workspace(file, applications, system, externalSystems, relations, checkouts, documentation, ui,
            frontends, contracts, settings);
    }

    /**
     * Creates a workspace without contracts of the applications.
     *
     * @param file            see the components
     * @param applications    see the components
     * @param system          see the components
     * @param externalSystems see the components
     * @param relations       see the components
     * @param checkouts       see the components
     * @param documentation   see the components
     * @param ui              see the components
     * @param frontends       see the components
     */
    public Workspace(final Path file, final List<Application> applications, final SystemSettings system,
            final List<ExternalSystem> externalSystems, final List<DeclaredRelation> relations,
            final Path checkouts, final DocumentationSettings documentation, final UiSettings ui,
            final List<Frontend> frontends) {
        this(file, applications, system, externalSystems, relations, checkouts, documentation, ui, frontends, null);
    }

    /**
     * The contracts the workspace declares for an application.
     *
     * @param application name of the application
     * @return the contracts; empty if the workspace declares none
     */
    public ApplicationContracts contracts(final String application) {
        return contracts.stream().filter(entry -> entry.application().equals(application)).findFirst()
            .orElseGet(() -> new ApplicationContracts(application, null, null));
    }

    /**
     * Creates a workspace without frontends.
     *
     * @param file            see the components
     * @param applications    see the components
     * @param system          see the components
     * @param externalSystems see the components
     * @param relations       see the components
     * @param checkouts       see the components
     * @param documentation   see the components
     * @param ui              see the components
     */
    public Workspace(final Path file, final List<Application> applications, final SystemSettings system,
            final List<ExternalSystem> externalSystems, final List<DeclaredRelation> relations,
            final Path checkouts, final DocumentationSettings documentation, final UiSettings ui) {
        this(file, applications, system, externalSystems, relations, checkouts, documentation, ui, null);
    }

    /**
     * Creates a workspace with the default settings of the web UI.
     *
     * @param file            absolute workspace file
     * @param applications    at least one application
     * @param system          settings or {@code null}
     * @param externalSystems external systems or {@code null}
     * @param relations       relationships or {@code null}
     * @param checkouts       folder for fetched repositories or {@code null}
     * @param documentation   settings of the pages or {@code null}
     */
    public Workspace(final Path file, final List<Application> applications, final SystemSettings system,
            final List<ExternalSystem> externalSystems, final List<DeclaredRelation> relations,
            final Path checkouts, final DocumentationSettings documentation) {
        this(file, applications, system, externalSystems, relations, checkouts, documentation, null);
    }

    /**
     * Creates a workspace without settings of the documentation pages.
     *
     * @param file            absolute workspace file
     * @param applications    at least one application
     * @param system          settings or {@code null}
     * @param externalSystems external systems or {@code null}
     * @param relations       relationships or {@code null}
     * @param checkouts       folder for fetched repositories or {@code null}
     */
    public Workspace(final Path file, final List<Application> applications, final SystemSettings system,
            final List<ExternalSystem> externalSystems, final List<DeclaredRelation> relations,
            final Path checkouts) {
        this(file, applications, system, externalSystems, relations, checkouts, null);
    }

    /**
     * Creates a workspace without external systems and declared relationships and with the default system settings.
     *
     * @param file         absolute workspace file
     * @param applications at least one application
     */
    public Workspace(final Path file, final List<Application> applications) {
        this(file, applications, null, null, null, null, null);
    }

    /**
     * Creates a workspace with the default folder for fetched repositories.
     *
     * @param file            absolute workspace file
     * @param applications    at least one application
     * @param system          settings or {@code null}
     * @param externalSystems external systems or {@code null}
     * @param relations       relationships or {@code null}
     */
    public Workspace(final Path file, final List<Application> applications, final SystemSettings system,
            final List<ExternalSystem> externalSystems, final List<DeclaredRelation> relations) {
        this(file, applications, system, externalSystems, relations, null, null);
    }

    /**
     * Project directory of an application of this workspace; see {@link Application#projectDirectory(Path)}.
     *
     * @param application application of this workspace
     * @return the project directory, or empty when the artifacts come from the repository
     */
    public Optional<Path> projectDirectory(final Application application) {
        return application.projectDirectory(checkouts);
    }

    /**
     * Folders in which the sources of the analysed state of an application are looked for, in this order: the copy
     * of a fixed state, which a run analyses whenever the project directory stands at another state, then the
     * project directory.
     *
     * @param application application of this workspace
     * @return the folders, empty when the artifacts come from the repository
     */
    public List<Path> sourceDirectories(final Application application) {
        final List<Path> folders = new ArrayList<>();
        application.project().fixedCopy(checkouts).ifPresent(folders::add);
        projectDirectory(application).ifPresent(folders::add);
        return List.copyOf(folders);
    }

    /**
     * Folder of the workspace file; relative paths refer to it, and the entry page is written there.
     *
     * @return the folder
     */
    public Path directory() {
        return file.getParent();
    }

    /**
     * The folders a run of this workspace writes to and that may therefore be shown: the folder of the workspace file,
     * the output folder of every application, the folder of the system overview and that of the documentation pages.
     * They may lie outside the folder of the workspace file, e.g. in the build folder of the repository.
     *
     * @return absolute, normalised folders without duplicates, the folder of the workspace file first
     */
    public List<Path> outputFolders() {
        final Set<Path> folders = new LinkedHashSet<>();
        folders.add(absolute(directory()));
        applications.forEach(application -> folders.add(absolute(application.output().directory())));
        if (system != null && system.output() != null) {
            folders.add(absolute(system.output()));
        }
        if (documentation != null && documentation.directory() != null) {
            folders.add(absolute(documentation.directory()));
        }
        return List.copyOf(folders);
    }

    private Path absolute(final Path folder) {
        return directory().resolve(folder).toAbsolutePath().normalize();
    }

    /**
     * Checks the rules across applications and the system: unique names of applications and external systems,
     * unique output directories, no default output directory inside the project directory of an application, and
     * declared relationships that refer to known participants in a consistent way.
     *
     * @return broken rules; empty if the workspace is valid
     */
    public List<WorkspaceViolation> validate() {
        final List<WorkspaceViolation> violations = new ArrayList<>();
        final Set<String> names = new HashSet<>();
        final Map<Path, String> outputs = new HashMap<>();
        for (final Application application : applications) {
            if (!names.add(application.name())) {
                violations.add(new WorkspaceViolation(application.name(), "the name is used more than once"));
            }
            final Path output = application.output().directory();
            final String owner = outputs.putIfAbsent(output, application.name());
            if (owner != null) {
                violations.add(new WorkspaceViolation(application.name(),
                    "output directory " + output + " is also used by " + owner));
            }
            if (!application.output().explicit()) {
                for (final Application other : applications) {
                    final boolean inBuild = other.hasBuild() && output.startsWith(other.build().directory());
                    final boolean inProject = projectDirectory(other).filter(output::startsWith).isPresent();
                    if (inBuild || inProject) {
                        violations.add(new WorkspaceViolation(application.name(), "default output directory "
                            + output + " lies in the project directory of " + other.name()
                            + "; name it explicitly with output to write there"));
                    }
                }
            }
            if (output.equals(system.output())) {
                violations.add(new WorkspaceViolation(application.name(),
                    "output directory " + output + " is also the output directory of the system overview"));
            }
        }
        for (final ExternalSystem external : externalSystems) {
            if (!names.add(external.name())) {
                violations.add(new WorkspaceViolation(null,
                    "external system " + external.name() + ": the name is used more than once"));
            }
        }
        validateRelations(violations);
        for (final ApplicationContracts entry : contracts) {
            if (application(entry.application()) == null) {
                violations.add(new WorkspaceViolation(null, "contracts of unknown application "
                    + entry.application()));
            }
        }
        return List.copyOf(violations);
    }

    private void validateRelations(final List<WorkspaceViolation> violations) {
        final Map<String, RelationKind> kinds = new HashMap<>();
        for (final DeclaredRelation relation : relations) {
            final String subject = "relation from " + relation.from() + " to " + relation.to() + relation.at() + ": ";
            final boolean fromApplication = application(relation.from()) != null;
            final boolean toApplication = application(relation.to()) != null;
            if (!fromApplication && external(relation.from()) == null) {
                violations.add(new WorkspaceViolation(null, subject + "unknown participant " + relation.from()));
            }
            if (!toApplication && external(relation.to()) == null) {
                violations.add(new WorkspaceViolation(null, subject + "unknown participant " + relation.to()));
            }
            if (relation.from().equals(relation.to())) {
                violations.add(new WorkspaceViolation(null, subject + "a participant cannot relate to itself"));
            }
            if (fromApplication && relation.client() == null) {
                violations.add(new WorkspaceViolation(null, subject + "name the client of " + relation.from()));
            }
            if (!fromApplication && relation.client() != null) {
                violations.add(new WorkspaceViolation(null, subject + "client is only allowed from an application"));
            }
            if (!toApplication && relation.interfaceName() != null) {
                violations.add(new WorkspaceViolation(null,
                    subject + "interface is only allowed to an application"));
            }
            if (relation.kind() != null) {
                final RelationKind other = kinds.putIfAbsent(relation.from() + " -> " + relation.to(),
                    relation.kind());
                if (other != null && other != relation.kind()) {
                    violations.add(new WorkspaceViolation(null, subject + "kind " + relation.kind().fileName()
                        + " contradicts kind " + other.fileName() + " of another relation between the same pair"));
                }
            }
        }
    }

    /**
     * The application with a name.
     *
     * @param name the name
     * @return the application or {@code null}
     */
    public Application application(final String name) {
        return applications.stream().filter(application -> application.name().equals(name)).findFirst()
            .orElse(null);
    }

    /**
     * The external system with a name.
     *
     * @param name the name
     * @return the external system or {@code null}
     */
    public ExternalSystem external(final String name) {
        return externalSystems.stream().filter(external -> external.name().equals(name)).findFirst().orElse(null);
    }

    /**
     * Whether a run covers all applications, so that a system overview can be made.
     *
     * @param names names of the selected applications; empty for all
     * @return {@code true} if no selection restricts the run
     */
    public static boolean complete(final Set<String> names) {
        return names == null || names.isEmpty();
    }

    /**
     * Restricts the workspace to the named applications, keeping their order.
     *
     * @param names names of the applications; empty for all
     * @return the selected workspace
     * @throws IllegalArgumentException if a name is unknown
     */
    public Workspace select(final Set<String> names) {
        if (names == null || names.isEmpty()) {
            return this;
        }
        final Set<String> known = new HashSet<>();
        applications.forEach(application -> known.add(application.name()));
        final List<String> unknown = names.stream().filter(name -> !known.contains(name)).sorted().toList();
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("unknown application(s) " + String.join(", ", unknown)
                + "; known: " + String.join(", ", applications.stream().map(Application::name).toList()));
        }
        return new Workspace(file,
            applications.stream().filter(application -> names.contains(application.name())).toList(), system,
            externalSystems, relations, checkouts, null, null, frontends, contracts.stream()
                .filter(entry -> names.contains(entry.application())).toList(), deployment);
    }
}
