package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.source.SourceCopies;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Writes the two diagrams of the system overview: the component diagram and the context map, each as nomnoml,
 * PlantUML and HTML page.
 */
public interface SystemDiagramPort {

    /**
     * Writes into the output directory of the system.
     *
     * @param system   the system
     * @param settings settings with output directory and language
     * @return the written files, sorted
     */
    List<Path> write(SystemModel system, SystemSettings settings);

    /**
     * Writes into the output directory of the system; links into files of fetched repositories lead to their copies
     * where the hosting service offers no web view.
     *
     * @param system   the system
     * @param settings settings with output directory and language
     * @param copies   the copies of the repositories the run fetched
     * @return the written files, sorted
     */
    default List<Path> write(final SystemModel system, final SystemSettings settings, final SourceCopies copies) {
        return write(system, settings);
    }

    /**
     * Returns the texts of the diagrams of the system, the input of their images.
     *
     * @param system   the system
     * @param settings settings of the system overview
     * @return the texts, without folder; none by default
     */
    default List<DiagramText> texts(final SystemModel system, final SystemSettings settings) {
        return List.of();
    }

    /**
     * Returns the texts of the diagrams of the system, the input of their images, with links into the copies of the
     * fetched repositories.
     *
     * @param system   the system
     * @param settings settings of the system overview
     * @param copies   the copies of the repositories the run fetched
     * @return the texts, without folder; those without copies by default
     */
    default List<DiagramText> texts(final SystemModel system, final SystemSettings settings,
            final SourceCopies copies) {
        return texts(system, settings);
    }

    /**
     * Writes the images of the diagrams of the system and removes images that are no longer produced.
     *
     * @param images   images named by their path below the output directory
     * @param obsolete paths of images to remove
     * @param settings settings of the system overview
     * @return the written files; none by default
     */
    default List<Path> writeImages(final List<Document> images, final Set<String> obsolete,
            final SystemSettings settings) {
        return List.of();
    }
}
