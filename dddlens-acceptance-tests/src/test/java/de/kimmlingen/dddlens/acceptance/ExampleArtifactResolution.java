package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Resolution of artifacts for the acceptance tests: the artifact id names a folder with class files (an example
 * application or a module of dddlens), the class path is the class path of the tests. This is the same input the
 * single-application runs of the acceptance tests use, so both ways can be compared byte by byte. The renderers of
 * the images come, as for the single-application runs, from the Maven repository of the build: images are on by
 * default, and the examples shown to users are run with them.
 */
final class ExampleArtifactResolution implements ArtifactResolutionPort {

    private final Function<String, Path> classes;

    private static final String RENDERER = "dddlens-renderer-";

    private final List<List<ArtifactCoordinate>> requests = new ArrayList<>();

    private final MimaArtifactResolutionAdapter repository = new MimaArtifactResolutionAdapter();

    /**
     * Creates the resolution.
     *
     * @param classes class folder of an artifact id
     */
    ExampleArtifactResolution(final Function<String, Path> classes) {
        this.classes = classes;
    }

    /**
     * Resolution of the example applications.
     *
     * @return the resolution
     */
    static ExampleArtifactResolution examples() {
        return new ExampleArtifactResolution(Examples::classes);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public AnalysisInput resolve(final List<ArtifactCoordinate> analysis, final List<ArtifactCoordinate> classpath,
            final RepositorySettings settings) {
        if (!analysis.isEmpty() && analysis.stream().allMatch(coordinate -> coordinate.artifactId()
            .startsWith(RENDERER))) {
            return repository.resolve(analysis, classpath, settings);
        }
        final List<ArtifactCoordinate> all = new ArrayList<>(analysis);
        all.addAll(classpath);
        requests.add(List.copyOf(all));
        final List<Path> entries = new ArrayList<>();
        for (final ArtifactCoordinate coordinate : analysis) {
            final Path folder = classes.apply(coordinate.artifactId());
            if (!Files.isDirectory(folder)) {
                throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS,
                    "Cannot resolve " + coordinate + ": not found in the build of the examples");
            }
            entries.add(folder);
        }
        return new AnalysisInput(entries, Examples.classpath());
    }

    /**
     * Coordinates requested so far, one list per application.
     *
     * @return the requests
     */
    List<List<ArtifactCoordinate>> requests() {
        return List.copyOf(requests);
    }
}
