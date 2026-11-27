package de.kimmlingen.dddlens.application.port.out;

import de.kimmlingen.dddlens.application.model.AnalysisInput;
import de.kimmlingen.dddlens.application.model.TypeInventory;

/**
 * Reads the types of the analysed application from class files without loading them.
 */
public interface TypeInventoryPort {

    /**
     * Reads all types of the analysed entries; dependencies are only used to resolve supertypes.
     *
     * @param input class input
     * @return the types
     */
    TypeInventory read(AnalysisInput input);
}
