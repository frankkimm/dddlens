package de.kimmlingen.dddlens.adapter.out.plugins;

import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionInfo;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionOrigin;
import de.kimmlingen.dddlens.spi.DddlensExtension;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.Locale;
import java.util.Objects;

/**
 * An extension found by the registry.
 *
 * @param extension its description
 * @param origin    where it comes from
 * @param source    jar or Maven coordinate it was loaded from; empty for the shipped ones
 * @param enabled   {@code false} if the user switched it off
 * @param instance  the extension itself
 */
public record LoadedExtension(Extension extension, ExtensionOrigin origin, String source, boolean enabled,
        DddlensExtension instance) {

    /**
     * Checks the components.
     *
     * @param extension description; not {@code null}
     * @param origin    origin; not {@code null}
     * @param source    source; {@code null} becomes empty
     * @param enabled   whether it is used
     * @param instance  the extension; not {@code null}
     */
    public LoadedExtension {
        Objects.requireNonNull(extension, "extension");
        Objects.requireNonNull(origin, "origin");
        source = source == null ? "" : source;
        Objects.requireNonNull(instance, "instance");
    }

    /**
     * Describes the extension for reports, exports and {@code --version}.
     *
     * @return the description
     */
    public ExtensionInfo info() {
        return new ExtensionInfo(extension.id(), extension.kind().name().toLowerCase(Locale.ROOT).replace('_', '-'),
            extension.version(), origin, source, enabled);
    }
}
