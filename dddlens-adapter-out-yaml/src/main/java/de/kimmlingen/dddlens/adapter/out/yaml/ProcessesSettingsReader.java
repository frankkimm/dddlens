package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessesConfig;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the section {@code processes} of {@code dddlens.yaml}: whether process models are read, patterns of
 * performers and deployed models, and messages mapped onto channels.
 */
final class ProcessesSettingsReader {

    private ProcessesSettingsReader() {
    }

    /**
     * Reads the section {@code processes}.
     *
     * @param name name of the file, for messages
     * @param doc  the section; {@code null} if absent
     * @return the settings
     * @throws DddlensException for a pattern that does not hold
     */
    static ProcessesConfig read(final String name, final ConfigurationDocument.ProcessesDocument doc) {
        if (doc == null) {
            return ProcessesConfig.DEFAULTS;
        }
        final List<ProcessesConfig.WorkerPattern> workers = new ArrayList<>();
        if (doc.workers() != null) {
            for (final ConfigurationDocument.WorkerDocument worker : doc.workers()) {
                final ProcessesConfig.WorkerPattern.Kind kind;
                try {
                    kind = ProcessesConfig.WorkerPattern.Kind.parse(worker.kind());
                } catch (final IllegalArgumentException e) {
                    throw invalid(name + ": processes.workers: unknown kind " + worker.kind()
                        + "; known are step, companion and jump");
                }
                workers.add(new ProcessesConfig.WorkerPattern(worker.implementing(), worker.key(), worker.workType(),
                    worker.method(), worker.registeredBy(), kind));
            }
        }
        final List<ProcessesConfig.DeploymentPattern> deployments = new ArrayList<>();
        if (doc.deployments() != null) {
            for (final ConfigurationDocument.DeploymentDocument deployment : doc.deployments()) {
                final String kind = deployment.kind() == null ? "resource" : deployment.kind().strip();
                if (!"resource".equals(kind) && !"processId".equals(kind)) {
                    throw invalid(name + ": processes.deployments: unknown kind " + kind
                        + "; known are resource and processId");
                }
                deployments.add(new ProcessesConfig.DeploymentPattern(deployment.configuration(),
                    "processId".equals(kind)));
            }
        }
        final List<ProcessesConfig.MessageMapping> messages = doc.messages() == null ? List.of()
            : doc.messages().stream().map(message -> new ProcessesConfig.MessageMapping(message.message(),
                message.channel(), message.contract())).toList();
        final ProcessesConfig result = new ProcessesConfig(doc.enabled() == null || doc.enabled(), workers,
            deployments, messages);
        final List<String> violations = result.violations();
        if (!violations.isEmpty()) {
            throw invalid(name + ": " + String.join(" ", violations));
        }
        return result;
    }

    private static DddlensException invalid(final String message) {
        return new DddlensException(DddlensException.INVALID_CONFIGURATION, message);
    }
}
