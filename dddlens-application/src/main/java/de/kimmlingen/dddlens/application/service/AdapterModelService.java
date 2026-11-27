package de.kimmlingen.dddlens.application.service;

import de.kimmlingen.dddlens.application.model.AnalysisInput;
import de.kimmlingen.dddlens.application.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.application.port.out.SchemaPort;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.Objects;

/**
 * Adds the adapters at the edges of the application to the architecture model: the adapter information read from
 * the code and the foreign keys of the database schema.
 */
public class AdapterModelService {

    private final AdapterSourcePort adapterSourcePort;
    private final SchemaPort schemaPort;

    /**
     * Creates the service.
     *
     * @param adapterSourcePort source of the adapter information
     * @param schemaPort        source of the foreign keys
     */
    public AdapterModelService(final AdapterSourcePort adapterSourcePort, final SchemaPort schemaPort) {
        this.adapterSourcePort = Objects.requireNonNull(adapterSourcePort, "adapterSourcePort");
        this.schemaPort = Objects.requireNonNull(schemaPort, "schemaPort");
    }

    /**
     * Adds the adapter information to a model.
     *
     * @param model         the model with the roles of the types
     * @param configuration the configuration
     * @param input         class directories and archives of the application and its class path
     * @return the model with adapters; without section {@code adapters} in the configuration only with the
     *         interfaces of the system: controllers, clients, message channels and the database
     */
    public ArchitectureModel enrich(final ArchitectureModel model, final DddlensConfiguration configuration,
            final AnalysisInput input) {
        final DddlensConfiguration.AdaptersConfig adapters = configuration.adapters();
        AdapterModel adapterModel = adapterSourcePort.read(model, configuration, input);
        if (adapters != null && adapters.outPackage() != null && adapters.portPackage() != null) {
            adapterModel = adapterModel.withForeignKeys(schemaPort.foreignKeys(input, adapters.liquibase()));
        }
        return model.withAdapters(adapterModel);
    }
}
