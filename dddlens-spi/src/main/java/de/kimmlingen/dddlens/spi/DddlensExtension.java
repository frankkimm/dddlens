package de.kimmlingen.dddlens.spi;

/**
 * An extension of dddlens. Every extension point extends this interface.
 */
public interface DddlensExtension {

    /**
     * Describes the extension.
     *
     * @return identifier, kind and versions
     */
    Extension describe();

    /**
     * Called once after all extensions are loaded and before the first use; the default does nothing.
     *
     * @param context the other extensions and the version of dddlens
     */
    default void initialise(final ExtensionContext context) {
        // nothing to prepare
    }
}
