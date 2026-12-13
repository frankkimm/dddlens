package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.Build;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/**
 * Documents the applications of a workspace file ({@code dddlens:workspace}). Runs in any folder, also without a
 * POM; artifacts are resolved with the local repository, mirrors and credentials of the running Maven session.
 */
@Mojo(name = "workspace", requiresProject = false, aggregator = true, threadSafe = true)
public class WorkspaceMojo extends AbstractMojo {

    /** Default name of the workspace file. */
    static final String DEFAULT_WORKSPACE = "dddlens-workspace.yaml";

    private final Supplier<RunWorkspaceUseCase> runWorkspace;

    /** Workspace file; default: {@code dddlens-workspace.yaml} in the current folder. */
    @Parameter(property = "dddlens.workspace")
    private File workspace;

    /** Only these applications (comma separated on the command line); default: all. */
    @Parameter(property = "dddlens.applications")
    private List<String> applications;

    /** Runs no build commands; analyses the existing artifacts. */
    @Parameter(property = "dddlens.noBuild", defaultValue = "false")
    private boolean noBuild;

    /** Time limit of builds without their own, e.g. {@code 90s}, {@code 20m}, {@code 1h}; default: 30m. */
    @Parameter(property = "dddlens.buildTimeout")
    private String buildTimeout;

    /** Passes the output of the builds on line by line. */
    @Parameter(property = "dddlens.verbose", defaultValue = "false")
    private boolean verbose;

    /** Skips the goal. */
    @Parameter(property = "dddlens.skip", defaultValue = "false")
    private boolean skip;

    /** Classes or sources for all applications: {@code auto}, {@code classes} or {@code sources}; default: as in
     *  the workspace file. */
    @Parameter(property = "dddlens.source")
    private String source;

    /** Folder for fetched repositories; default: {@code .dddlens/repositories} next to the workspace file. */
    @Parameter(property = "dddlens.checkouts")
    private File checkouts;

    /** {@code false} to fetch no repositories and use existing copies only. */
    @Parameter(property = "dddlens.fetch", defaultValue = "true")
    private boolean fetch = true;

    /** The running plugin; its {@code <dependencies>} in the POM of the project are extensions. */
    @Parameter(defaultValue = "${plugin}", readonly = true)
    private PluginDescriptor plugin;

    /** Identifiers of extensions to switch off, e.g. {@code java-kafka}; adds to {@code plugins.disable}. */
    @Parameter
    private List<String> disabledPlugins;

    private Path workspaceFile;

    /**
     * Creates the goal with the use case of the composition root, wired only when the goal runs, with the extensions
     * of the workspace file and of the plugin.
     */
    public WorkspaceMojo() {
        this.runWorkspace = () -> new DddlensRunner(plugins()).runWorkspace();
    }

    /**
     * The extensions of the run: those of the plugin and of the workspace file; a workspace that names deliveries
     * demands the module for them, which is then resolved like the renderers from the repositories of the build.
     *
     * @return the settings
     */
    PluginSettings plugins() {
        final PluginSettings own = MojoPlugins.settings(plugin, disabledPlugins);
        return workspaceFile == null || !Files.isRegularFile(workspaceFile) ? own
            : DddlensRunner.plugins(workspaceFile).and(own);
    }

    /**
     * Creates the goal with another use case, e.g. in tests.
     *
     * @param runWorkspace use case that runs a workspace
     */
    WorkspaceMojo(final Supplier<RunWorkspaceUseCase> runWorkspace) {
        this.runWorkspace = Objects.requireNonNull(runWorkspace, "runWorkspace");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("dddlens skipped.");
            return;
        }
        workspaceFile = (workspace == null ? Path.of(DEFAULT_WORKSPACE) : workspace.toPath()).toAbsolutePath()
            .normalize();
        final Path file = workspaceFile;
        final SourceSelection selection = source == null || source.isBlank() ? null
            : SourceSelection.ofFileName(source).orElseThrow(() -> new MojoExecutionException("Unknown source '"
                + source + "'; use auto, classes or sources."));
        final RunOptions options = new RunOptions(noBuild, verbose, timeout(), null, selection,
            checkouts == null ? null : checkouts.toPath(), fetch);
        getLog().info("dddlens – workspace " + file);
        final WorkspaceResult result;
        try {
            result = runWorkspace.get().execute(new RunWorkspaceCommand(file,
                applications == null ? null : new LinkedHashSet<>(applications), options,
                new MavenLogProgress(getLog(), file.getParent())));
        } catch (final DddlensException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
        final List<String> summary = MavenLogProgress.summary(result);
        summary.forEach(getLog()::info);
        if (!result.successful()) {
            throw new MojoFailureException("dddlens: at least one application failed\n" + String.join("\n", summary));
        }
    }

    private Duration timeout() throws MojoExecutionException {
        if (buildTimeout == null || buildTimeout.isBlank()) {
            return null;
        }
        try {
            final Duration duration = Build.parseTimeout(buildTimeout.trim());
            if (duration.isZero()) {
                throw new IllegalArgumentException("build timeout must be positive: " + buildTimeout);
            }
            return duration;
        } catch (final IllegalArgumentException e) {
            throw new MojoExecutionException("Invalid dddlens.buildTimeout '" + buildTimeout + "': "
                + e.getMessage(), e);
        }
    }
}
