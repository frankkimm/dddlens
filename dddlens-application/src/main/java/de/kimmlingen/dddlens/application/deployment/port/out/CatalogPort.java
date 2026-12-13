package de.kimmlingen.dddlens.application.deployment.port.out;

import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import java.util.List;

/**
 * Reads the entries of files of a software catalogue with the extensions of the run.
 */
public interface CatalogPort {

    /**
     * Reads the entries of a file.
     *
     * @param file path of the file as shown
     * @param text its text
     * @return the entries; empty if no extension reads catalogues
     */
    List<CatalogEntry> entries(String file, String text);
}
