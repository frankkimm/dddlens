package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.application.diagrams.port.in.GenerateDiagramsCommand;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelCommand;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.finding.Finding;
import java.io.File;
import java.util.List;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

/**
 * Renders the architecture diagrams and the assignment report of the project ({@code dddlens:diagram}).
 */
@Mojo(name = "diagram", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true,
    requiresDependencyResolution = ResolutionScope.TEST)
public class DiagramMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    /** Configuration file. */
    @Parameter(property = "dddlens.config", defaultValue = "${project.basedir}/dddlens.yaml")
    private File configFile;

    /** Class directories to analyse; defaults to the output directory of the project. */
    @Parameter
    private List<File> classesDirectories;

    /** Further artifacts to analyse ({@code groupId:artifactId}); they must be dependencies of the project. */
    @Parameter
    private List<String> artifacts;

    /** Output directory. */
    @Parameter(property = "dddlens.outputDirectory", defaultValue = "${project.build.directory}/dddlens")
    private File outputDirectory;

    /** Raises strict-capable warnings to errors. */
    @Parameter(property = "dddlens.strict", defaultValue = "false")
    private boolean strict;

    /** Fails the build on error findings. */
    @Parameter(property = "dddlens.failOnError", defaultValue = "true")
    private boolean failOnError;

    /** Skips the goal. */
    @Parameter(property = "dddlens.skip", defaultValue = "false")
    private boolean skip;

    /** Classes of the build or sources of the project: {@code auto}, {@code classes} or {@code sources}. */
    @Parameter(property = "dddlens.source", defaultValue = "auto")
    private String source;

    /** The running plugin; its {@code <dependencies>} in the POM of the project are extensions. */
    @Parameter(defaultValue = "${plugin}", readonly = true)
    private PluginDescriptor plugin;

    /** Identifiers of extensions to switch off, e.g. {@code java-kafka}. */
    @Parameter
    private List<String> disabledPlugins;

    private DddlensRunner wired;

    /**
     * Creates the goal; the use cases of the composition root are wired when it runs.
     */
    public DiagramMojo() {
        // wired when the goal runs, with the extensions of the plugin
    }

    private DddlensRunner runner() {
        if (wired == null) {
            wired = new DddlensRunner(MojoPlugins.settings(plugin, disabledPlugins));
        }
        return wired;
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
        try (ProjectEntries.GoalInput goal = ProjectEntries.prepare(project, classesDirectories, artifacts, source,
                runner().compileSources(), runner().collectCodeFacts())) {
            document(goal.input());
        } catch (final DddlensException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }

    private void document(final AnalysisInput input) throws MojoExecutionException, MojoFailureException {
        final GenerationResult result;
        try {
            final BuildModelResult model = runner().buildArchitectureModel().execute(
                new BuildModelCommand(configFile.toPath(), input, strict));
            result = runner().generateDiagrams().execute(new GenerateDiagramsCommand(model, input, outputDirectory.toPath()));
        } catch (final DddlensException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
        for (final Finding finding : result.findings()) {
            switch (finding.severity()) {
                case ERROR -> getLog().error(finding.message());
                case WARNING -> getLog().warn(finding.message());
                case INFO -> getLog().info(finding.message());
            }
        }
        getLog().info("dddlens wrote " + result.files().size() + " files to " + outputDirectory);
        if (failOnError && !result.successful()) {
            throw new MojoFailureException("dddlens found " + result.errorCount() + " error(s); see " + result.report());
        }
    }
}
