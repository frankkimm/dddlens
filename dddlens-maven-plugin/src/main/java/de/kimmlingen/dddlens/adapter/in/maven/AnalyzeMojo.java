package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationCommand;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.File;
import java.util.List;
import java.util.Locale;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

/**
 * Goal {@code analyze}: proposes the configuration of the project from its classes. Without configuration the goal
 * writes it to {@code configFile}; an existing configuration stays unchanged and the proposal goes into the folder
 * {@code analysis} of the output directory, next to report and export. The goal is bound to no phase.
 */
@Mojo(name = "analyze", threadSafe = true, requiresDependencyResolution = ResolutionScope.TEST)
public class AnalyzeMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    @Parameter(property = "dddlens.config", defaultValue = "${project.basedir}/dddlens.yaml")
    private File configFile;

    @Parameter
    private List<File> classesDirectories;

    @Parameter
    private List<String> artifacts;

    @Parameter(property = "dddlens.outputDirectory", defaultValue = "${project.build.directory}/dddlens")
    private File outputDirectory;

    @Parameter(property = "dddlens.profile")
    private String profile;

    @Parameter(property = "dddlens.basePackage")
    private String basePackage;

    @Parameter(property = "dddlens.language", defaultValue = "en")
    private String language;

    @Parameter(property = "dddlens.failOnPartial", defaultValue = "false")
    private boolean failOnPartial;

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
    public AnalyzeMojo() {
        // wired when the goal runs, with the extensions of the plugin
    }

    private DddlensRunner runner() {
        if (wired == null) {
            wired = new DddlensRunner(MojoPlugins.settings(plugin, disabledPlugins));
        }
        return wired;
    }

    /**
     * Analyses the project and logs profile, files and agreement.
     *
     * @throws MojoExecutionException for invalid input or an error while writing
     * @throws MojoFailureException   for a partial proposal with {@code failOnPartial}
     */
    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        final AnalysisResult result;
        try (ProjectEntries.GoalInput goal = ProjectEntries.prepare(project, classesDirectories, artifacts, source,
                runner().compileSources(), runner().collectCodeFacts())) {
            result = runner().analyzeApplication().execute(new AnalyzeApplicationCommand(goal.input(), configFile.toPath(),
                outputDirectory.toPath().resolve("analysis"), new AnalysisOptions(profile, basePackage, language)));
        } catch (final DddlensException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
        getLog().info("dddlens analysis: profile " + result.selectedProfile() + " (" + String.format(Locale.ROOT,
            "%.2f", result.score()) + "), " + result.typesWithRole() + " of " + result.typesInScope()
            + " types with a role, " + result.openTypes() + " open");
        if (result.configurationWritten() != null) {
            getLog().info("dddlens wrote " + result.configurationWritten());
        } else {
            getLog().info("dddlens kept " + configFile + " and wrote the proposal " + result.proposalFile()
                + (result.agreement() == null ? "" : "; agreement " + String.format(Locale.ROOT, "%.1f",
                    result.agreement() * 100) + " % (" + result.deviations() + " deviations)"));
            if (result.existingProblem() != null) {
                getLog().warn("No comparison with the configuration: " + result.existingProblem());
            }
        }
        getLog().info("Report: " + result.report());
        if (result.partial()) {
            getLog().warn("dddlens could only make a partial proposal; see " + result.report());
            if (failOnPartial) {
                throw new MojoFailureException("dddlens could only make a partial proposal; see " + result.report());
            }
        }
    }
}
