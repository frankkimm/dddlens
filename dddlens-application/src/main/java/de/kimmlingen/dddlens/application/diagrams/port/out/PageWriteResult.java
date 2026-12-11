package de.kimmlingen.dddlens.application.diagrams.port.out;

import java.util.List;

/**
 * What writing the pages did in the target folder.
 *
 * @param written files written, relative to the target folder
 * @param removed own files of earlier runs removed
 * @param foreign files of the same name that dddlens did not write and left unchanged
 */
public record PageWriteResult(List<String> written, List<String> removed, List<String> foreign) {

    /**
     * Copies the lists.
     *
     * @param written written files or {@code null}
     * @param removed removed files or {@code null}
     * @param foreign foreign files or {@code null}
     */
    public PageWriteResult {
        written = written == null ? List.of() : List.copyOf(written);
        removed = removed == null ? List.of() : List.copyOf(removed);
        foreign = foreign == null ? List.of() : List.copyOf(foreign);
    }
}
