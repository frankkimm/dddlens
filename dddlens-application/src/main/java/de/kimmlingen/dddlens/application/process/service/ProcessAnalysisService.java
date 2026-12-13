package de.kimmlingen.dddlens.application.process.service;

import de.kimmlingen.dddlens.application.process.port.out.ProcessModelPort;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.process.PerformerReach;
import de.kimmlingen.dddlens.domain.process.ProcessAssembly;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessMessages;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Adds the business processes of an application to its model: reads the process models among the entries of the
 * analysis and in the further sources, groups them into processes with versions and binds their steps to the code
 * that performs them. Without models and without code that works with processes the model stays as it is.
 */
public class ProcessAnalysisService {

    /** Name of an application whose name is unknown, as origin of its models. */
    static final String UNNAMED = "application";

    private final ProcessModelPort models;

    /**
     * Creates the service.
     *
     * @param models finds and reads the models
     */
    public ProcessAnalysisService(final ProcessModelPort models) {
        this.models = Objects.requireNonNull(models, "models");
    }

    /**
     * Adds the processes.
     *
     * @param model         the model with its adapters
     * @param configuration configuration of the run; {@code processes.enabled: false} reads no models
     * @param input         entries of the analysis and further sources of models
     * @param strict        {@code true} to raise strict-capable warnings to errors
     * @return the model with its processes and their findings
     */
    public ArchitectureModel analyse(final ArchitectureModel model, final DddlensConfiguration configuration,
            final AnalysisInput input, final boolean strict) {
        if (input == null || !configuration.processes().enabled()) {
            return model;
        }
        final String application = application(input);
        final ProcessModelPort.ModelsRead read = models.read(application, input.analysisEntries(),
            input.processSources(), input.provenance() == null ? null : input.provenance().sourceDirectory());
        final ProcessCode code = model.adapters().processCode();
        if (read.models().isEmpty() && read.unreadable().isEmpty() && code.empty()) {
            return model;
        }
        final List<Finding> findings = new ArrayList<>();
        read.unreadable().forEach(entry -> findings.add(Finding.of(FindingCategory.PROCESS_MODEL_UNREADABLE, null,
            entry.path(), entry.reason())));
        code.unusedPatterns().forEach(pattern -> {
            final int colon = pattern.indexOf(": ");
            findings.add(Finding.of(FindingCategory.PROCESS_PATTERN_UNUSED, null, pattern.substring(colon + 2),
                pattern.substring(0, colon)));
        });
        final ProcessFacts assembled = ProcessAssembly.assemble(application, read.models(), code, findings);
        final ProcessFacts facts = assembled.withMessages(ProcessMessages.link(assembled, model.adapters().channels()
            .stream().filter(MessageChannel::named).map(MessageChannel::name).toList(), configuration.processes()
                .messages().stream().map(mapping -> new ProcessMessages.Mapping(mapping.message(), mapping.channel(),
                    mapping.contract())).toList()));
        return model.withProcesses(facts.withSends(sends(model, code))).withFindings(findings.stream()
            .map(finding -> finding.inMode(strict)).toList());
    }

    /** The channels the code of each performer sends on, through all it reaches in the application. */
    private static List<ProcessFacts.SentChannels> sends(final ArchitectureModel model, final ProcessCode code) {
        return code.performers().stream().map(performer -> performer.type()).distinct().map(type -> {
            final List<String> channels = PerformerReach.sent(model, PerformerReach.types(model, type)).stream()
                .map(MessageChannel::name).distinct().toList();
            return channels.isEmpty() ? null : new ProcessFacts.SentChannels(type.qualifiedName(), channels);
        }).filter(Objects::nonNull).toList();
    }

    /**
     * The name of the application for the origin of its models.
     *
     * @param input the input
     * @return its name, or a neutral one
     */
    static String application(final AnalysisInput input) {
        final String name = input.provenance().applicationName();
        return name == null || name.isBlank() ? UNNAMED : name;
    }
}
