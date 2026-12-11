package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.domain.output.Document;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Writes pages into a target folder next to handwritten documentation, without ever changing a file it did not
 * write.
 */
public interface PageOutputPort {

    /**
     * Writes the pages, keeps the list of the files it wrote and removes its own files of earlier runs that are no
     * longer written.
     *
     * @param directory the target folder
     * @param pages     the pages
     * @param scope     names of the files this run is responsible for, e.g. the pages of selected applications; an
     *                  own file outside of it is neither written nor removed. {@code null} for all files.
     * @return what was written, removed and left unchanged as foreign
     */
    PageWriteResult write(Path directory, List<Document> pages, Set<String> scope);
}
