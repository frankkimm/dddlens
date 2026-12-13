package de.kimmlingen.dddlens.spi.catalog;

import java.util.Objects;

/**
 * A file of a software catalogue; it may hold several documents.
 *
 * @param path path of the file as it is shown
 * @param text content
 */
public record CatalogFile(String path, String text) {

    /**
     * Validates.
     *
     * @param path not {@code null}
     * @param text not {@code null}
     */
    public CatalogFile {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(text, "text");
    }
}
