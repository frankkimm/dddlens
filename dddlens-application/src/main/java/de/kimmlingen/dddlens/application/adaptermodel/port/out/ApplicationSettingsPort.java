package de.kimmlingen.dddlens.application.adaptermodel.port.out;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import java.util.Map;

/**
 * Reads the configuration files of the analysed application, e.g. its {@code application.yaml} with profiles, to
 * give keys the code reads their values. Nothing is resolved from the environment.
 */
public interface ApplicationSettingsPort {

    /**
     * Reads the configuration of an application.
     *
     * @param input the analysed entries of the application, folders or archives, whose resources hold the files
     * @return the keys with their values per profile; empty if the application has no configuration files
     */
    Map<String, ConfigurationValue> read(AnalysisInput input);
}
