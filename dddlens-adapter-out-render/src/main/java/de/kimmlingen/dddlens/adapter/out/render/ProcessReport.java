package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.EventDefinition;
import de.kimmlingen.dddlens.domain.process.Process;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.MessageLink;
import de.kimmlingen.dddlens.domain.process.ProcessConnections;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessVersion;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.StepBinding;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.ProcessParts.MessageFlow;
import de.kimmlingen.dddlens.domain.process.ProcessParts.Participant;
import de.kimmlingen.dddlens.domain.process.Work;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Section of the assignment report about the BPMN processes of the application: per process its versions and where
 * they are deployed, the elements with work type and performer, and the participants of the collaboration.
 */
final class ProcessReport {

    private ProcessReport() {
    }

    /**
     * Appends the section; nothing without processes.
     *
     * @param facts  the processes of the application
     * @param labels labels in the configured language
     * @param out    lines of the report
     */
    static void render(final ProcessFacts facts, final Labels labels, final List<String> out) {
        if (facts.entries().isEmpty()) {
            return;
        }
        out.add("## " + labels.get("report.processes"));
        out.add("");
        out.add(labels.get("report.processes.intro"));
        out.add("");
        for (final ProcessEntry entry : facts.entries()) {
            entry(facts, entry, labels, out);
        }
    }

    private static void entry(final ProcessFacts facts, final ProcessEntry entry, final Labels labels,
            final List<String> out) {
        final Process process = entry.process();
        out.add("### " + escape(process.label()) + " (`" + entry.key() + "`)");
        out.add("");
        for (final ProcessVersion version : entry.versions()) {
            out.add("- " + labels.get(version == entry.leading() ? "report.processes.leading"
                : "report.processes.version") + ": `" + escape(version.label()) + "`, " + labels.get(version.deployed()
                    ? "report.processes.deployed" : "report.processes.notDeployed"));
        }
        if (!entry.deployedBy().isEmpty()) {
            out.add("- " + labels.get("report.processes.deployedBy") + ": " + entry.deployedBy().stream()
                .map(name -> "`" + name + "`").collect(Collectors.joining(", ")));
        }
        entry.differences().forEach(difference -> out.add("- " + labels.get("report.processes.difference") + ": `"
            + escape(difference) + "`"));
        out.add("");
        out.add("| " + labels.get("report.processes.element") + " | " + labels.get("report.processes.kind") + " | "
            + labels.get("report.processes.workType") + " | " + labels.get("report.processes.performer") + " | "
            + labels.get("report.processes.details") + " |");
        out.add("|---|---|---|---|---|");
        for (final ProcessElement element : process.elements()) {
            if (element.kind() == ElementKind.ANNOTATION) {
                continue;
            }
            out.add("| " + escape(element.label()) + " (`" + element.id() + "`) | " + element.kind().label()
                + eventDefinition(element) + " | " + work(element.work()) + " | " + performers(facts.bindings(
                    entry.key(), element.id()), entry.leading().model().origin().application(), labels) + " | "
                + details(element, entry.leading().model()) + " |");
        }
        out.add("");
        connections(ProcessConnections.of(facts, entry), labels, out);
        participants(entry.leading().model(), process, labels, out);
    }

    /** The messages with senders and channel, the errors with throwers, the variables with readers and writers. */
    private static void connections(final ProcessConnections connections, final Labels labels,
            final List<String> out) {
        if (!connections.messages().isEmpty()) {
            out.add("| " + labels.get("report.processes.message") + " | " + labels.get("report.processes.element")
                + " | " + labels.get("report.processes.senders") + " | " + labels.get("report.processes.channel")
                + " |");
            out.add("|---|---|---|---|");
            for (final ProcessConnections.MessageUse message : connections.messages()) {
                out.add("| " + code(message.name()) + " | " + codes(message.elements()) + " | "
                    + (message.senders().isEmpty() ? message.external() ? labels.get("report.processes.external")
                        : "–" : codes(message.senders())) + " | " + channel(message.link(), labels) + " |");
            }
            out.add("");
        }
        if (!connections.errors().isEmpty()) {
            out.add("| " + labels.get("report.processes.error") + " | " + labels.get("report.processes.element")
                + " | " + labels.get("report.processes.throwers") + " |");
            out.add("|---|---|---|");
            connections.errors().forEach(error -> out.add("| " + code(error.code()) + " | " + codes(error.elements())
                + " | " + (error.throwers().isEmpty() ? "–" : codes(error.throwers())) + " |"));
            out.add("");
        }
        if (!connections.variables().isEmpty()) {
            out.add("| " + labels.get("report.processes.variable") + " | " + labels.get("report.processes.readers")
                + " | " + labels.get("report.processes.writers") + " |");
            out.add("|---|---|---|");
            connections.variables().forEach(variable -> out.add("| " + code(variable.name()) + " | "
                + (variable.readers().isEmpty() ? "–" : codes(variable.readers())) + " | "
                + (variable.writers().isEmpty() ? "–" : codes(variable.writers())) + " |"));
            out.add("");
        }
    }

    private static String channel(final MessageLink link, final Labels labels) {
        if (link == null) {
            return "–";
        }
        return (link.channel() != null ? code(link.channel()) : labels.get("report.processes.contract") + " "
            + code(link.contract())) + " – " + labels.get("report.processes.link." + link.basis().label());
    }

    private static String code(final String text) {
        return "`" + escape(text) + "`";
    }

    private static String codes(final List<String> texts) {
        return texts.stream().map(ProcessReport::code).collect(Collectors.joining("<br>"));
    }

    private static String eventDefinition(final ProcessElement element) {
        return element.kind().event() && element.eventDefinition() != null
            && element.eventDefinition() != EventDefinition.NONE
            ? " (" + element.eventDefinition().name().toLowerCase(Locale.ROOT) + ")" : "";
    }

    private static String work(final Work work) {
        final List<String> parts = new ArrayList<>();
        if (work.workType() != null) {
            parts.add("`" + escape(work.workType()) + "`");
        }
        work.companions().forEach(companion -> parts.add((companion.eventType() == null ? ""
            : companion.eventType() + ": ") + "`" + escape(companion.workType()) + "`"));
        return parts.isEmpty() ? "–" : String.join("<br>", parts);
    }

    private static String performers(final List<StepBinding> bindings, final String own, final Labels labels) {
        if (bindings.isEmpty()) {
            return "–";
        }
        return bindings.stream().map(binding -> "`" + binding.performer().type().qualifiedName()
            + (binding.performer().method() == null || binding.performer().method().isBlank() ? ""
                : "#" + binding.performer().method()) + "`" + (binding.application().isEmpty() || binding.application().equals(own) ? ""
                    : " (" + binding.application() + ")") + " – " + labels.get("report.processes.basis."
                        + binding.typeSource().label())).distinct().collect(Collectors.joining("<br>"));
    }

    private static String details(final ProcessElement element, final ProcessModel model) {
        final List<String> parts = new ArrayList<>();
        if (element.calledProcess() != null) {
            parts.add("→ `" + escape(element.calledProcess()) + "`");
        }
        if (element.decision() != null) {
            parts.add("DMN `" + escape(element.decision()) + "`");
        }
        if (element.message() != null) {
            parts.add("✉ `" + escape(model.message(element.message()).map(message -> message.name() == null
                ? message.id() : message.name()).orElse(element.message())) + "`");
        }
        if (element.error() != null) {
            parts.add("⚡ `" + escape(model.error(element.error()).map(error -> error.code() == null
                ? error.id() : error.code()).orElse(element.error())) + "`");
        }
        if (element.timer() != null) {
            parts.add("⏱ `" + escape(element.timer().expression()) + "`");
        }
        if (element.attachedTo() != null) {
            parts.add("@ `" + element.attachedTo() + "`");
        }
        return parts.isEmpty() ? "–" : String.join("<br>", parts);
    }

    private static void participants(final ProcessModel model, final Process process, final Labels labels,
            final List<String> out) {
        if (model.participants().isEmpty()) {
            return;
        }
        out.add("**" + labels.get("report.processes.participants") + "**: " + model.participants().stream()
            .map(ProcessReport::participant).collect(Collectors.joining(", ")));
        out.add("");
        for (final MessageFlow flow : model.messageFlows()) {
            out.add("- " + (flow.name() == null ? "" : escape(flow.name()) + ": ") + end(model, process, flow.source())
                + " → " + end(model, process, flow.target()));
        }
        if (!model.messageFlows().isEmpty()) {
            out.add("");
        }
    }

    /** An end of a message flow: a pool or an element, by its name. */
    private static String end(final ProcessModel model, final Process process, final String id) {
        return model.participants().stream().filter(participant -> participant.id().equals(id)).findFirst()
            .map(ProcessReport::participant).or(() -> process.element(id).map(element -> escape(element.label())))
            .orElse("`" + id + "`");
    }

    private static String participant(final Participant participant) {
        return (participant.name() == null ? "`" + participant.id() + "`" : escape(participant.name()))
            + (participant.processRef() == null ? "" : " (`" + participant.processRef() + "`)");
    }

    private static String escape(final String text) {
        return text.replace("|", "\\|").replace("\n", " ");
    }
}
