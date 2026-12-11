package com.example.acme.dddlens.faulty;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.SpiVersion;
import java.util.List;

/**
 * A technology that fails while it reads the endpoints of a class annotated with {@code @AcmeService}.
 */
public class FailingTechnology implements JavaTechnology {

    /** Text of the failure. */
    public static final String FAILURE = "broken on purpose";

    /**
     * Creates the technology.
     */
    public FailingTechnology() {
        // nothing to prepare
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return new Extension("acme-failing", ExtensionKind.TECHNOLOGY, "1.0.0", SpiVersion.CURRENT, "java");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public boolean controller(final JavaType type, final JavaCode code) {
        return type.annotated("com.example.acme.AcmeService");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Operation> endpoints(final JavaType type, final JavaCode code) {
        throw new IllegalStateException(FAILURE);
    }
}
