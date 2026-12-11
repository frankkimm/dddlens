package de.kimmlingen.dddlens.application.adaptermodel.port.out;

import de.kimmlingen.dddlens.application.adaptermodel.model.AdapterCode;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;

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
