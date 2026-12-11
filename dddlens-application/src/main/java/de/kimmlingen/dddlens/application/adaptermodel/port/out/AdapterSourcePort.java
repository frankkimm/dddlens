package de.kimmlingen.dddlens.application.adaptermodel.port.out;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;

/**
 * Reads the adapters at the edges of the analysed application: inbound adapters with the interfaces they offer,
 * outbound adapters with ports, clients and repositories, persistence types and mappers.
 */
public interface AdapterSourcePort {

    /**
     * Reads the adapter information.
     *
     * @param model         the model with the roles of the types
     * @param configuration the configuration; its section {@code adapters} names the packages to look at
     * @param input         class directories and archives of the application and its class path
     * @return the adapter information without foreign keys; types missing on the class path are left out
     */
    AdapterModel read(ArchitectureModel model, DddlensConfiguration configuration, AnalysisInput input);
}
