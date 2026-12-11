package com.example.acme.dddlens.faulty;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaMethod;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.adapter.out.java.api.PathMappings;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.SpiVersion;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A technology that reads the methods annotated with {@code @AcmeRoute} as endpoints under another path, so that it
 * contradicts the technology {@code acme-routes}.
 */
public class ConflictingTechnology implements JavaTechnology {

    /** Path this technology gives every route. */
    public static final String PATH = "/elsewhere";

    /**
     * Creates the technology.
     */
    public ConflictingTechnology() {
        // nothing to prepare
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return new Extension("acme-conflicting", ExtensionKind.TECHNOLOGY, "1.0.0", SpiVersion.CURRENT, "java");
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
        final List<Operation> result = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        for (final JavaMethod method : type.methods()) {
            if (method.annotated("com.example.acme.AcmeRoute")) {
                PathMappings.add(result, seen, method, new HttpEndpoint("POST", PATH, method.name()));
            }
        }
        return result;
    }
}
