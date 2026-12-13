package de.kimmlingen.dddlens.spi.catalog;

import de.kimmlingen.dddlens.spi.DddlensExtension;
import java.util.List;

/**
 * Reads entries of a software catalogue.
 */
public interface CatalogExtension extends DddlensExtension {

    /**
     * Reads the entries of a catalogue file.
     *
     * @param file the file
     * @return the entries; the default finds none
     */
    default List<CatalogFact> entries(final CatalogFile file) {
        return List.of();
    }
}
