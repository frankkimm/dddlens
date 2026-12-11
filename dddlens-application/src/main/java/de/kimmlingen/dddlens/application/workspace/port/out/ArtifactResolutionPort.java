package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.util.List;

/**
 * Resolves artifacts by their coordinates, including their dependencies.
 */
public interface ArtifactResolutionPort {

    /**
     * Resolves the analysed artifacts and the class path. The analysed archives keep the given order; the class path
     * holds the compile and runtime dependencies of all artifacts in the order of the dependency tree, without
     * duplicates and without the analysed archives.
     *
     * @param analysis   analysed artifacts, each with a version
     * @param classpath  further artifacts, each with a version
     * @param repository where to resolve from
     * @return analysed archives and class path
     * @throws DddlensException with {@link DddlensException#UNRESOLVABLE_ARTIFACTS} naming the coordinates that
     *     cannot be resolved
     */
    AnalysisInput resolve(List<ArtifactCoordinate> analysis, List<ArtifactCoordinate> classpath,
        RepositorySettings repository);
}
