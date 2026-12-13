package de.kimmlingen.dddlens.application.process.service;

import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.OpenPerformer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessDeployment;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Puts the values of the configuration files into what the code does with processes: a work type, a message or a
 * resource written as placeholder {@code ${key}} becomes each fixed value of the key in any profile. A performer
 * whose key has no fixed value is open; other uses without value are left out.
 */
public final class ProcessCodeSettings {

    private ProcessCodeSettings() {
    }

    /**
     * Tells whether the code names values of the configuration.
     *
     * @param code the process code
     * @return {@code true} if anything has the source {@link TypeSource#CONFIGURATION}
     */
    public static boolean needsSettings(final ProcessCode code) {
        return code.performers().stream().anyMatch(performer -> configured(performer.workType().value()))
            || code.uses().stream().anyMatch(use -> configured(use.value()))
            || code.deployments().stream().anyMatch(deployment -> deployment.resources().stream()
                .anyMatch(ProcessCodeSettings::configured));
    }

    /**
     * Puts in the values.
     *
     * @param code     the process code
     * @param settings the values of the configuration files by key
     * @return the code with the values
     */
    public static ProcessCode resolve(final ProcessCode code, final Map<String, ConfigurationValue> settings) {
        final List<Performer> performers = new ArrayList<>();
        final List<OpenPerformer> open = new ArrayList<>(code.openPerformers());
        for (final Performer performer : code.performers()) {
            final String value = performer.workType().value();
            if (!configured(value)) {
                performers.add(performer);
                continue;
            }
            final Set<String> values = values(value, settings);
            if (values.isEmpty()) {
                open.add(new OpenPerformer(performer.type(), performer.method(), "", 0,
                    "the configuration has no value for " + value));
            }
            values.forEach(found -> performers.add(new Performer(performer.type(), performer.method(),
                new NamedValue(found, TypeSource.CONFIGURATION), performer.kind())));
        }
        final List<ProcessCodeUse> uses = new ArrayList<>();
        for (final ProcessCodeUse use : code.uses()) {
            if (!configured(use.value())) {
                uses.add(use);
                continue;
            }
            values(use.value(), settings).forEach(found -> uses.add(new ProcessCodeUse(use.type(), use.method(),
                use.kind(), found, TypeSource.CONFIGURATION)));
        }
        final List<ProcessDeployment> deployments = new ArrayList<>();
        for (final ProcessDeployment deployment : code.deployments()) {
            final List<String> resources = new ArrayList<>();
            deployment.resources().forEach(resource -> resources.addAll(configured(resource)
                ? values(resource, settings) : Set.of(resource)));
            deployments.add(new ProcessDeployment(deployment.type(), resources, deployment.processIds(),
                deployment.resources().stream().anyMatch(ProcessCodeSettings::configured) ? TypeSource.CONFIGURATION
                    : deployment.source()));
        }
        return new ProcessCode(performers, deployments, uses, open, code.unusedPatterns());
    }

    private static boolean configured(final String value) {
        return value != null && value.strip().startsWith("${");
    }

    private static Set<String> values(final String placeholder, final Map<String, ConfigurationValue> settings) {
        final Optional<ConfigurationValue> named = ConfigurationValue.placeholder(placeholder);
        if (named.isEmpty()) {
            return Set.of();
        }
        final ConfigurationValue found = settings.get(named.get().key());
        return (found == null ? named.get() : found.with(named.get().values())).fixedValues();
    }
}
