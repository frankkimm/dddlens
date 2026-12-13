package de.kimmlingen.dddlens.spi;

import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterCodePort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.ApplicationSettingsPort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.SchemaPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.WovenSequenceDiagramPort;
import de.kimmlingen.dddlens.application.exploration.port.out.SourceFilePort;
import de.kimmlingen.dddlens.application.rolemodel.port.out.EnhancementPort;
import de.kimmlingen.dddlens.application.rolemodel.port.out.TypeInventoryPort;
import de.kimmlingen.dddlens.application.workspace.port.out.SourceCompilationPort;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;

/**
 * Reads the inputs of a project in one language: it provides the ports of the application that read a project. Its
 * technologies get the facts of the language in the form the language offers them.
 */
public interface LanguageExtension extends DddlensExtension {

    /**
     * Reads the types of the analysed entries.
     *
     * @return the port
     */
    TypeInventoryPort typeInventory();

    /**
     * Reads the adapters at the edges of the application with the technologies of the language.
     *
     * @return the port
     */
    AdapterSourcePort adapterSource();

    /**
     * Opens the code of the adapters.
     *
     * @return the port
     */
    AdapterCodePort adapterCode();

    /**
     * Weaves marker interfaces into copies of the classes for the analysis of sequences.
     *
     * @return the port
     */
    EnhancementPort enhancement();

    /**
     * Draws the sequences of the use cases from the woven copies.
     *
     * @param code the code of the adapters
     * @return the port
     */
    WovenSequenceDiagramPort wovenSequences(AdapterCodePort code);

    /**
     * Reads the schema of the database.
     *
     * @return the port
     */
    SchemaPort schema();

    /**
     * Reads the configuration files of the application, to give configuration keys in the code their values. A
     * language without such files keeps the default, which finds none.
     *
     * @return the port
     */
    default ApplicationSettingsPort settings() {
        return input -> java.util.Map.of();
    }

    /**
     * Compiles sources for an analysis without a build.
     *
     * @return the port
     */
    SourceCompilationPort sourceCompilation();

    /**
     * Locates the source file of a type.
     *
     * @return the port
     */
    SourceFilePort sourceFiles();

    /**
     * Tells what the technologies of the language name: groups of libraries, framework packages and the annotations
     * of inbound interfaces, services and persistence types.
     *
     * @return the hints
     */
    TechnologyHints hints();

    /**
     * Names the environment variables that set a configuration property, in the order they are looked up. A language
     * without such a rule keeps the default, which names none.
     *
     * @param key the key of the property, e.g. {@code shipments.queue}
     * @return the names of the variables, e.g. {@code SHIPMENTS_QUEUE}
     */
    default java.util.List<String> environmentNames(final String key) {
        return java.util.List.of();
    }
}
