package de.kimmlingen.dddlens.application.adaptermodel.service;

import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.ApplicationSettingsPort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.SchemaPort;
import de.kimmlingen.dddlens.application.process.service.ProcessCodeSettings;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationRead;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Adds the adapters at the edges of the application to the architecture model: the adapter information read from
 * the code, the values of the configuration keys its channels are named by and the foreign keys of the database
 * schema.
 */
public class AdapterModelService {

    private final AdapterSourcePort adapterSourcePort;
    private final SchemaPort schemaPort;
    private final ApplicationSettingsPort settingsPort;

    /**
     * Creates the service without configuration files.
     *
     * @param adapterSourcePort source of the adapter information
     * @param schemaPort        source of the foreign keys
     */
    public AdapterModelService(final AdapterSourcePort adapterSourcePort, final SchemaPort schemaPort) {
        this(adapterSourcePort, schemaPort, input -> Map.of());
    }

    /**
     * Creates the service.
     *
     * @param adapterSourcePort source of the adapter information
     * @param schemaPort        source of the foreign keys
     * @param settingsPort      source of the configuration of the application
     */
    public AdapterModelService(final AdapterSourcePort adapterSourcePort, final SchemaPort schemaPort,
            final ApplicationSettingsPort settingsPort) {
        this.adapterSourcePort = Objects.requireNonNull(adapterSourcePort, "adapterSourcePort");
        this.schemaPort = Objects.requireNonNull(schemaPort, "schemaPort");
        this.settingsPort = Objects.requireNonNull(settingsPort, "settingsPort");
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
        // the configuration files are read once: every property the application reads is shown with its values
        final Map<String, ConfigurationValue> settings = settingsPort.read(input);
        if (adapterModel.channels().stream().anyMatch(channel -> channel.configuration() != null
            || channel.destination() != null && channel.destination().choice() != null)) {
            adapterModel = adapterModel.withChannels(channel -> withValues(channel, settings));
        }
        if (ProcessCodeSettings.needsSettings(adapterModel.processCode())) {
            adapterModel = adapterModel.withProcessCode(ProcessCodeSettings.resolve(adapterModel.processCode(),
                settings));
        }
        adapterModel = withConfiguration(adapterModel, settings);
        if (adapters != null && adapters.outPackage() != null && adapters.portPackage() != null) {
            adapterModel = adapterModel.withForeignKeys(schemaPort.foreignKeys(input, adapters.liquibase()));
        }
        final List<Finding> findings = new ArrayList<>(adapterModel.conflicts().stream()
            .map(conflict -> Finding.of(FindingCategory.FACT_CONFLICT, conflict.type(), conflict.type().simpleName()
                + "." + conflict.member(), conflict.firstSource(), conflict.secondSource(), conflict.first(),
                conflict.second())).toList());
        if (adapters != null) {
            findings.addAll(orphanGroupEntries(adapters, configuration, adapterModel));
        }
        return model.withAdapters(adapterModel).withFindings(findings);
    }

    /**
     * Entries of the groups of the outbound adapters that place no outbound adapter: a class name of another type or
     * a package pattern without one below it.
     */
    private static List<Finding> orphanGroupEntries(final DddlensConfiguration.AdaptersConfig adapters,
            final DddlensConfiguration configuration, final AdapterModel adapterModel) {
        final Set<TypeRef> outbound = new HashSet<>();
        adapterModel.outbound().forEach(adapter -> outbound.add(adapter.type()));
        final List<Finding> findings = new ArrayList<>();
        adapters.groups().forEach((group, names) -> names.stream()
            .filter(name -> configuration.resolveTypes(name, adapterModel.analysedTypes()).stream()
                .noneMatch(outbound::contains))
            .forEach(name -> findings.add(Finding.of(FindingCategory.ORPHAN_CONFIG_ENTRY, null,
                "adapters.out.groups." + group + "[" + name + "] (outbound adapter)"))));
        return findings;
    }

    /**
     * The keys of the configuration the application reads: those its code reads, with their values from the
     * configuration files, and those the files give a placeholder {@code ${…}}, whose value comes from outside.
     */
    private static AdapterModel withConfiguration(final AdapterModel model,
            final Map<String, ConfigurationValue> settings) {
        final Map<String, ConfigurationRead> reads = new TreeMap<>();
        model.configuration().forEach(read -> reads.merge(read.key(), read.withValues(settings.getOrDefault(
            read.key(), read.setting())), ConfigurationRead::merge));
        settings.values().stream().filter(AdapterModelService::placeholder)
            .forEach(setting -> reads.putIfAbsent(setting.key(), new ConfigurationRead(setting, null, List.of())));
        return reads.isEmpty() && model.configuration().isEmpty() ? model
            : model.withConfiguration(List.copyOf(reads.values()));
    }

    /** Whether a key of the files takes its value from outside in some profile. */
    private static boolean placeholder(final ConfigurationValue setting) {
        return setting.values().values().stream().anyMatch(value -> value.contains("${"));
    }

    /**
     * Gives the key of a channel and the key its distribution depends on the values of the configuration files; these
     * come first, the default in the code applies only without them.
     */
    private static MessageChannel withValues(final MessageChannel channel,
            final Map<String, ConfigurationValue> settings) {
        MessageChannel result = channel;
        if (channel.configuration() != null) {
            final ConfigurationValue found = settings.get(channel.configuration().key());
            if (found != null) {
                result = result.withConfiguration(found.with(channel.configuration().values()));
            }
        }
        if (channel.destination() != null && channel.destination().choice() != null) {
            final ConfigurationValue found = settings.get(channel.destination().choice().setting().key());
            if (found != null) {
                result = result.withDestination(channel.destination().withSetting(found));
            }
        }
        return result;
    }
}
