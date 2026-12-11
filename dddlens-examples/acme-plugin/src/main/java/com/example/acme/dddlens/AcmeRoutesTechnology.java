package com.example.acme.dddlens;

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
import java.util.Optional;
import java.util.Set;

/**
 * Recognises the invented annotations of a company library as HTTP endpoints: {@code @AcmeService("/path")} on a
 * class serves requests, {@code @AcmeRoute(value = "sub", method = "GET")} on its methods are the endpoints.
 */
public class AcmeRoutesTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "acme-routes";

    static final String SERVICE = "com.example.acme.AcmeService";

    static final String ROUTE = "com.example.acme.AcmeRoute";

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public AcmeRoutesTechnology() {
        // nothing to prepare
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return new Extension(ID, ExtensionKind.TECHNOLOGY, "1.0.0", SpiVersion.CURRENT, "java");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public boolean controller(final JavaType type, final JavaCode code) {
        return !type.isInterface() && type.annotated(SERVICE);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> path(final JavaType type) {
        return type.annotation(SERVICE).flatMap(service -> service.text("value"));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Operation> endpoints(final JavaType type, final JavaCode code) {
        final Optional<String> typePath = path(type);
        if (typePath.isEmpty()) {
            return List.of();
        }
        final List<Operation> result = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        for (final JavaMethod method : type.methods()) {
            endpoint(method, typePath.get()).ifPresent(endpoint -> PathMappings.add(result, seen, method, endpoint));
        }
        return result;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<HttpEndpoint> endpoint(final JavaMethod method, final String typePath) {
        return method.annotation(ROUTE).map(route -> new HttpEndpoint(route.text("method").orElse("POST"), typePath,
            route.text("value").orElse("")));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Set<String> recognisedTypes() {
        return Set.of(SERVICE);
    }
}
