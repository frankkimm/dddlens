package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.output.Document;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Writes the outputs of a run.
 */
public interface OutputPort {

    /**
     * Writes diagrams, overview page and documents deterministically and removes obsolete files.
     *
     * @param directory     output directory
     * @param diagrams      rendered diagrams
     * @param documents     further outputs, each written under its file name, e.g. the assignment report
     * @param obsoleteFiles file names relative to the output directory that must not remain from an earlier run
     * @param environment   rendering environment (formats, file names, language)
     * @return written files, sorted
     */
    List<Path> write(Path directory, List<Diagram> diagrams, List<Document> documents, Set<String> obsoleteFiles,
        RenderingEnvironment environment);

    /**
     * Writes diagrams only, in all formats, without touching the overview page or other outputs; for diagrams written
     * again after the first run, e.g. the views of the use cases with their continuations in a workspace.
     *
     * @param directory   output directory
     * @param diagrams    rendered diagrams
     * @param environment rendering environment (formats, file names, language)
     * @return written files, sorted
     */
    default List<Path> writeDiagrams(final Path directory, final List<Diagram> diagrams,
            final RenderingEnvironment environment) {
        return List.of();
    }

    /**
     * Writes the overview page that lists the diagrams again, with further links below the title; for an overview
     * written without images, once a page it links to exists, e.g. the overview of the system. Nothing is written
     * when the output has no such overview.
     *
     * @param directory   output directory of the first run
     * @param diagrams    the diagrams of the first run, in the order of the overview
     * @param links       text to relative path of the further links, in order
     * @param environment rendering environment (formats, file names, language)
     * @return written files, sorted
     */
    default List<Path> writeOverview(final Path directory, final List<DiagramText> diagrams,
            final Map<String, String> links, final RenderingEnvironment environment) {
        return List.of();
    }
}
