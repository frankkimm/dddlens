package de.kimmlingen.dddlens.adapter.out.java.feign;

import de.kimmlingen.dddlens.adapter.out.java.api.DeclaredClient;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaAnnotation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Feign (Spring Cloud OpenFeign and the older Netflix variant): declared clients with name, address and path.
 */
public class FeignTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-feign";

    private static final List<String> CLIENTS = List.of("org.springframework.cloud.openfeign.FeignClient",
        "org.springframework.cloud.netflix.feign.FeignClient");

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public FeignTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public Optional<DeclaredClient> declaredClient(final JavaType type) {
        if (!type.isInterface()) {
            return Optional.empty();
        }
        return type.annotation(CLIENTS).map(annotation -> new DeclaredClient(
            first(annotation, "name").or(() -> first(annotation, "value")).orElse(null),
            first(annotation, "url").orElse(null), first(annotation, "path").orElse(null)));
    }

    @Override
    public Set<String> recognisedTypes() {
        return Set.copyOf(CLIENTS);
    }

    private static Optional<String> first(final JavaAnnotation annotation, final String property) {
        return annotation.texts(property).stream().findFirst();
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("org.springframework.cloud:spring-cloud-openfeign", LibraryGroup.HTTP_CLIENT)
            .library("org.springframework.cloud:spring-cloud-starter-openfeign", LibraryGroup.HTTP_CLIENT)
            .library("io.github.openfeign", LibraryGroup.HTTP_CLIENT);
    }
}
