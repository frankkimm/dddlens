package com.example.acme.dddlens.faulty;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;

/**
 * A technology built for a version of the extension points dddlens does not offer.
 */
public class OldSpiTechnology implements JavaTechnology {

    /**
     * Creates the technology.
     */
    public OldSpiTechnology() {
        // nothing to prepare
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return new Extension("acme-old", ExtensionKind.TECHNOLOGY, "0.9.0", "0.0", "java");
    }
}
