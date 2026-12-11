package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.InputBasis;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import de.kimmlingen.dddlens.application.workspace.port.in.CollectCodeFactsCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.CollectCodeFactsUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.CompileSourcesCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.CompileSourcesUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.CompiledInput;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import org.apache.maven.artifact.Artifact;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.project.MavenProject;

/**
 * Determines what the goals of dddlens analyse in a project: the class directories (by default the output directory
 * of the project) and the named dependencies; all other dependencies form the class path.
 */
final class ProjectEntries {

    private ProjectEntries() {
    }

    /**
     * Collects the input of a goal: the classes of the build, or, if requested or if the project has no compiled
     * classes, its sources compiled by dddlens.
     *
     * @param project            the project
     * @param classesDirectories class directories to analyse, empty for the output directory of the project
     * @param artifacts          dependencies to analyse as {@code groupId:artifactId}, {@code null} for none
     * @param source             {@code auto}, {@code classes} or {@code sources}
     * @param compileSources     use case that compiles the sources
     * @param collectCode        use case that collects the key figures of the code
     * @return the input; closing it removes the folder of compiled sources
     * @throws MojoExecutionException for an unknown source or an artifact that is no dependency
     */
    static GoalInput prepare(final MavenProject project, final List<File> classesDirectories,
            final List<String> artifacts, final String source, final CompileSourcesUseCase compileSources,
            final CollectCodeFactsUseCase collectCode) throws MojoExecutionException {
        final SourceSelection selection = SourceSelection.ofFileName(source == null ? "auto" : source)
            .orElseThrow(() -> new MojoExecutionException("Unknown source '" + source
                + "'; use auto, classes or sources."));
        final AnalysisInput classes = collect(project, classesDirectories, artifacts).withBasis(InputBasis.BUILD);
        final boolean ownOutput = classesDirectories == null || classesDirectories.isEmpty();
        final Path output = Path.of(project.getBuild().getOutputDirectory());
        final ProjectModule module = module(project, output);
        final boolean compiled = module.hasClasses();
        final boolean sources = ownOutput && module.analysable() && (selection == SourceSelection.SOURCES
            || selection == SourceSelection.AUTO && !compiled);
        if (!sources) {
            return new GoalInput(ownOutput ? classes.withCode(collectCode.execute(new CollectCodeFactsCommand(
                List.of(module)))) : classes, null);
        }
        final List<Path> others = classes.analysisEntries().stream().filter(entry -> !entry.equals(output)).toList();
        final String reason = selection == SourceSelection.SOURCES ? "sources requested"
            : "module " + project.getArtifactId() + " has no compiled classes";
        final CompiledInput input = compileSources.execute(new CompileSourcesCommand(List.of(module), others,
            classes.classpath(), project.getArtifactId(), project.getVersion(), reason));
        return new GoalInput(input.input(), input);
    }

    private static ProjectModule module(final MavenProject project, final Path output) {
        final List<Path> sources = project.getCompileSourceRoots().stream().map(Path::of)
            .filter(Files::isDirectory).toList();
        final List<Path> resources = project.getResources().stream().map(resource -> Path.of(resource.getDirectory()))
            .filter(Files::isDirectory).toList();
        final Properties properties = project.getProperties();
        final String release = properties.getProperty("maven.compiler.release",
            properties.getProperty("maven.compiler.source"));
        return new ProjectModule(new ArtifactCoordinate(project.getGroupId(), project.getArtifactId(),
            project.getVersion()), project.getBasedir() == null ? output.toAbsolutePath().getParent()
                : project.getBasedir().toPath(), sources, resources, output, release,
            properties.getProperty("project.build.sourceEncoding"), project.getPackaging());
    }

    /**
     * Input of a goal; closing it removes the folder of compiled sources, if there is one.
     *
     * @param input    the input
     * @param compiled compiled sources, or {@code null} for classes of the build
     */
    record GoalInput(AnalysisInput input, CompiledInput compiled) implements AutoCloseable {

        /**
         * Removes the folder of compiled sources.
         */
        @Override
        public void close() {
            if (compiled != null) {
                compiled.close();
            }
        }
    }

    /**
     * Collects entries and class path of a project.
     *
     * @param project            the project
     * @param classesDirectories class directories to analyse, empty for the output directory of the project
     * @param artifacts          dependencies to analyse as {@code groupId:artifactId}, {@code null} for none
     * @return entries and class path, named after the project
     * @throws MojoExecutionException if a named artifact is no dependency of the project
     */
    static AnalysisInput collect(final MavenProject project, final List<File> classesDirectories,
            final List<String> artifacts) throws MojoExecutionException {
        final List<Path> analysis = new ArrayList<>();
        if (classesDirectories == null || classesDirectories.isEmpty()) {
            final File output = new File(project.getBuild().getOutputDirectory());
            if (output.isDirectory()) {
                analysis.add(output.toPath());
            }
        } else {
            classesDirectories.forEach(dir -> analysis.add(dir.toPath()));
        }
        final Set<Path> classpath = new LinkedHashSet<>();
        for (final Artifact artifact : project.getArtifacts()) {
            if (artifact.getFile() == null) {
                continue;
            }
            final String key = artifact.getGroupId() + ":" + artifact.getArtifactId();
            if (artifacts != null && artifacts.contains(key)) {
                analysis.add(artifact.getFile().toPath());
            } else {
                classpath.add(artifact.getFile().toPath());
            }
        }
        if (artifacts != null) {
            for (final String key : artifacts) {
                final boolean found = project.getArtifacts().stream()
                    .anyMatch(artifact -> key.equals(artifact.getGroupId() + ":" + artifact.getArtifactId()));
                if (!found) {
                    throw new MojoExecutionException("Artifact " + key + " is no dependency of the project.");
                }
            }
        }
        return new AnalysisInput(analysis, List.copyOf(classpath)).withApplication(project.getArtifactId(),
            project.getVersion());
    }
}
