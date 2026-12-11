package de.kimmlingen.dddlens.spi;

import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionInfo;
import java.util.List;

/**
 * What an extension gets from dddlens once it is loaded: the other extensions, e.g. a language its technologies.
 */
public interface ExtensionContext {

    /**
     * Returns the enabled extensions of a type, sorted by identifier.
     *
     * @param type interface of the extensions, e.g. the technologies of a language
     * @param <T>  type of the extensions
     * @return the extensions; empty if there are none
     */
    <T extends DddlensExtension> List<T> extensions(Class<T> type);

    /**
     * Returns the extensions of a type the user switched off, sorted by identifier; they are not initialised and
     * serve only to name what is missing, e.g. the libraries of a switched off technology.
     *
     * @param type interface of the extensions
     * @param <T>  type of the extensions
     * @return the switched off extensions; empty if there are none
     */
    <T extends DddlensExtension> List<T> switchedOff(Class<T> type);

    /**
     * Returns the version of dddlens.
     *
     * @return the version, e.g. {@code 0.2.0}
     */
    String dddlensVersion();

    /**
     * Describes the extensions found so far, enabled or not, sorted by identifier; at the time of an output all
     * extensions of the run are found.
     *
     * @return the descriptions
     */
    List<ExtensionInfo> extensionsFound();
}
