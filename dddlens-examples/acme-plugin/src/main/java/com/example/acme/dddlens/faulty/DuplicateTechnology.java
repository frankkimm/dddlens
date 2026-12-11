package com.example.acme.dddlens.faulty;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.SpiVersion;

/**
 * A technology with the identifier of a technology shipped with dddlens.
 */
public class DuplicateTechnology implements JavaTechnology {

    /**
     * Creates the technology.
     */
    public DuplicateTechnology() {
        // nothing to prepare
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return new Extension("java-jaxrs", ExtensionKind.TECHNOLOGY, "1.0.0", SpiVersion.CURRENT, "java");
    }
}
