/**
 * Extension points of dddlens. An extension implements one of the interfaces of this package, describes itself with
 * {@link de.kimmlingen.dddlens.spi.DddlensExtension#describe()} and is found through the
 * {@link java.util.ServiceLoader}: a file {@code META-INF/services/<interface>} in its jar names the implementing
 * classes. A jar may hold any number of extensions. The extensions shipped with dddlens are found the same way.
 *
 * <p><strong>Not yet stable.</strong> Until version 1.0 of the extension points ({@link SpiVersion}) every minor
 * version may change them without notice; an extension names the version it was built for, and dddlens loads it only
 * if that version matches exactly.</p>
 */
package de.kimmlingen.dddlens.spi;
