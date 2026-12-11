package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.domain.output.Document;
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
