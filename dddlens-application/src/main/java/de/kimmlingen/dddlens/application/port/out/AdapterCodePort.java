package de.kimmlingen.dddlens.application.port.out;

import de.kimmlingen.dddlens.application.model.AdapterCode;
import de.kimmlingen.dddlens.application.model.RenderingEnvironment;

/**
 * Opens the code of the outbound adapters for sequence diagrams.
 */
public interface AdapterCodePort {

    /**
     * Opens the adapter code of the analysed entries and the class path.
     *
     * @param environment configuration (base package, {@code adapters.out}) and class input
     * @return the adapter code; must be closed
     */
    AdapterCode open(RenderingEnvironment environment);
}
