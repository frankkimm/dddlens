package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.port.in.AnalyzeApplicationCommand;
import de.kimmlingen.dddlens.application.port.in.AnalyzeApplicationUseCase;
import de.kimmlingen.dddlens.application.port.in.CompileSourcesUseCase;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.File;
import java.util.List;
import java.util.Locale;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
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

    private final AnalyzeApplicationUseCase analyzeApplication;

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

    private final CompileSourcesUseCase compileSources;

    /**
     * Creates the goal with the default wiring.
     */
    public AnalyzeMojo() {
        this(new DddlensRunner());
    }

    private AnalyzeMojo(final DddlensRunner wiring) {
        this.analyzeApplication = wiring.analyzeApplication();
        this.compileSources = wiring.compileSources();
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
                compileSources)) {
            result = analyzeApplication.execute(new AnalyzeApplicationCommand(goal.input(), configFile.toPath(),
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
