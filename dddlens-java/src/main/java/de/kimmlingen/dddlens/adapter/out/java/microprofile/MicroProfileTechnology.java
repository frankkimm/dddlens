package de.kimmlingen.dddlens.adapter.out.java.microprofile;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaAnnotation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaField;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaParameter;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.Optional;
import java.util.Set;

/**
 * MicroProfile: REST clients ({@code @RegisterRestClient}) and configuration values ({@code @ConfigProperty}).
 */
public class MicroProfileTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-microprofile";

    private static final String REST_CLIENT = "org.eclipse.microprofile.rest.client.inject.RegisterRestClient";

    private static final String CONFIG_PROPERTY = "org.eclipse.microprofile.config.inject.ConfigProperty";

    /** Default value of {@code @ConfigProperty} that stands for none. */
    private static final String UNCONFIGURED = "org.eclipse.microprofile.config.configproperty.unconfigureddvalue";

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public MicroProfileTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public boolean restClient(final JavaType type) {
        return type.isInterface() && type.annotated(REST_CLIENT);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> restClientKey(final JavaType type) {
        return type.annotation(REST_CLIENT).flatMap(client -> client.text("configKey"))
            .filter(key -> !key.isBlank());
    }

    @Override
    public Optional<String> configuredValue(final JavaField field) {
        return field.annotation(CONFIG_PROPERTY).flatMap(MicroProfileTechnology::placeholder);
    }

    @Override
    public Optional<String> configuredValue(final JavaParameter parameter) {
        return parameter.annotation(CONFIG_PROPERTY).flatMap(MicroProfileTechnology::placeholder);
    }

    /**
     * The key of a configuration property as placeholder, with its default value if it names one:
     * {@code ${name:default}}.
     */
    private static Optional<String> placeholder(final JavaAnnotation property) {
        return property.text("name").map(name -> property.text("defaultValue")
            .filter(fallback -> !UNCONFIGURED.equals(fallback))
            .map(fallback -> "${" + name + ":" + fallback + "}").orElse("${" + name + "}"));
    }

    @Override
    public Set<String> recognisedTypes() {
        return Set.of(REST_CLIENT);
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("org.eclipse.microprofile.rest.client", LibraryGroup.HTTP_CLIENT)
            .frameworks("org.eclipse.microprofile.");
    }
}
