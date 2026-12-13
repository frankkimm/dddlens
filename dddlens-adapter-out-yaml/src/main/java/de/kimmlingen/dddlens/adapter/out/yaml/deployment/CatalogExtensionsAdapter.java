package de.kimmlingen.dddlens.adapter.out.yaml.deployment;

import de.kimmlingen.dddlens.application.deployment.port.out.CatalogPort;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.spi.catalog.CatalogExtension;
import de.kimmlingen.dddlens.spi.catalog.CatalogFile;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads files of a software catalogue with the extensions for catalogues of the run.
 */
public final class CatalogExtensionsAdapter implements CatalogPort {

    private final List<CatalogExtension> extensions;

    /**
     * Creates the adapter.
     *
     * @param extensions the extensions for catalogues
     */
    public CatalogExtensionsAdapter(final List<CatalogExtension> extensions) {
        this.extensions = List.copyOf(extensions);
    }

    /** {@inheritDoc}. */
    @Override
    public List<CatalogEntry> entries(final String file, final String text) {
        final List<CatalogEntry> result = new ArrayList<>();
        for (final CatalogExtension extension : extensions) {
            extension.entries(new CatalogFile(file, text)).forEach(fact -> result.add(fact.entry(file)));
        }
        return result;
    }
}
