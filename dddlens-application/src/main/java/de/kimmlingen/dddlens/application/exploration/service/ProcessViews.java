package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.EventDefinition;
import de.kimmlingen.dddlens.domain.process.Process;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessVersion;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.process.MessageLink;
import de.kimmlingen.dddlens.domain.process.ProcessConnections;
import de.kimmlingen.dddlens.domain.process.ProcessVersions;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.process.ProcessCode.OpenPerformer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.WorkerProposal;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceIndex;
import de.kimmlingen.dddlens.domain.process.ProcessParts.MessageFlow;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The views of the BPMN processes of an application: the list, one process with the elements of a version, and the
 * text of a version for drawing it in the browser.
 */
final class ProcessViews {

    /** Findings about processes, from {@code DDDLENS-140} to {@code DDDLENS-152}. */
    private static final Set<String> CODES = Set.of("DDDLENS-140", "DDDLENS-141", "DDDLENS-142", "DDDLENS-143",
        "DDDLENS-144", "DDDLENS-145", "DDDLENS-146", "DDDLENS-147", "DDDLENS-148", "DDDLENS-149", "DDDLENS-150",
        "DDDLENS-151", "DDDLENS-152");

    private ProcessViews() {
    }

    /**
     * The processes of an application.
     *
     * @param loaded the application with its export
     * @return the view
     */
    static View.Processes processes(final LoadedApplication loaded) {
        final ProcessFacts facts = loaded.model().views().processes();
        final List<View.ProcessRow> rows = new ArrayList<>();
        for (final ProcessEntry entry : facts.entries()) {
            final List<ProcessElement> work = entry.process().elements().stream().filter(ProcessViews::needsCode)
                .toList();
            final long bound = work.stream().filter(element -> !facts.bindings(entry.key(), element.id()).isEmpty())
                .count();
            rows.add(new View.ProcessRow(ref(loaded.name(), entry), entry.versions().size(), entry.deployed(),
                work.size(), (int) bound, entry.deployedBy()));
        }
        return new View.Processes(ElementRef.application(loaded.name()), rows);
    }

    /**
     * One process with the elements of a version.
     *
     * @param loaded the application with its export
     * @param id     the key of the process, optionally with {@code @number} of a version
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown process or version
     */
    static View.ProcessDetail process(final LoadedApplication loaded, final String id) {
        return process(loaded, id, List.of(), List.of());
    }

    /**
     * One process with the elements of a version and its messages, connected to contract channels by name where the
     * application connects them to none of its channels.
     *
     * @param loaded    the application with its export
     * @param id        the key of the process, optionally with {@code @number} of a version
     * @param contracts  the contract channels of the workspace
     * @param deliveries the deliveries of the application, from the system overview
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown process or version
     */
    static View.ProcessDetail process(final LoadedApplication loaded, final String id,
            final List<ExportedSystem.ContractChannelDetail> contracts, final List<ProcessDelivery> deliveries) {
        return process(loaded, id, contracts, deliveries, List.of());
    }

    /**
     * One process with the elements of a version and its messages, connected to contract channels by name where the
     * application connects them to none of its channels.
     *
     * @param loaded    the application with its export
     * @param id        the key of the process, optionally with {@code @number} of a version
     * @param contracts  the contract channels of the workspace
     * @param deliveries the deliveries of the application, from the system overview
     * @param stepCalls  the other systems the steps of the processes of the application call, from the system
     *                   overview
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown process or version
     */
    static View.ProcessDetail process(final LoadedApplication loaded, final String id,
            final List<ExportedSystem.ContractChannelDetail> contracts, final List<ProcessDelivery> deliveries,
            final List<StepCall> stepCalls) {
        final ProcessFacts facts = loaded.model().views().processes().withStepCalls(stepCalls);
        final Choice choice = choose(facts, id, loaded.name());
        final ProcessEntry entry = choice.entry();
        final ProcessVersion shown = choice.version();
        final ProcessModel model = shown.model();
        final String application = loaded.name();
        final ProcessConnections connections = ProcessConnections.of(facts, entry);
        final List<View.ProcessVersionRow> versions = new ArrayList<>();
        final List<ProcessVersion> all = entry.versions();
        for (int index = 0; index < all.size(); index++) {
            final ProcessVersion version = all.get(index);
            versions.add(new View.ProcessVersionRow(index + 1, version.label(), version == entry.leading(),
                version.deployed(), version.model().hasLayout()));
        }
        final List<View.ProcessElementRow> elements = new ArrayList<>();
        for (final ProcessElement element : shown.process().elements()) {
            if (element.kind() == ElementKind.ANNOTATION) {
                continue;
            }
            elements.add(elementRow(facts, entry, model, element, application));
        }
        final List<View.ProcessParticipantRow> participants = model.participants().stream().map(participant ->
            new View.ProcessParticipantRow(participant.id(), participant.name(), participant.processRef(),
                participant.external())).toList();
        final List<View.ProcessFlowRow> flows = new ArrayList<>();
        for (final MessageFlow flow : model.messageFlows()) {
            flows.add(new View.ProcessFlowRow(flow.name(), end(model, shown.process(), flow.source()),
                end(model, shown.process(), flow.target())));
        }
        return new View.ProcessDetail(ref(application, entry), ElementRef.application(application),
            choice.number(), versions, elements, participants, flows, entry.deployedBy(), entry.differences(),
            findings(loaded, entry), messages(connections, entry, application, contracts), connections.errors()
                .stream().map(error -> new View.ProcessErrorRow(error.code(), steps(application, entry,
                    error.elements()), types(application, error.throwers()))).toList(), connections.variables()
                .stream().map(variable -> new View.ProcessVariableRow(variable.name(), steps(application, entry,
                    variable.readers()), mixed(application, entry, variable.writers()))).toList(),
            !entry.deployed() || deliveries == null ? List.of() : deliveries.stream().map(delivery ->
                new View.ProcessDeliveryRow(new ElementRef(ElementRef.Kind.ENVIRONMENT, null, delivery.environment(),
                    delivery.environment()), delivery.definition(), new ElementRef(ElementRef.Kind.CHART,
                        application, delivery.environment(), delivery.chart() + " · " + delivery.environment()),
                    delivery.release(), delivery.namespace())).toList());
    }

    /** The messages with their senders and channel, by name against the contracts where the export names none. */
    private static List<View.ProcessMessageRow> messages(final ProcessConnections connections,
            final ProcessEntry entry, final String application,
            final List<ExportedSystem.ContractChannelDetail> contracts) {
        final List<View.ProcessMessageRow> rows = new ArrayList<>();
        for (final ProcessConnections.MessageUse message : connections.messages()) {
            ElementRef channel = null;
            String basis = null;
            if (message.link() != null) {
                channel = message.link().channel() != null ? new ElementRef(ElementRef.Kind.CHANNEL, null,
                    message.link().channel(), message.link().channel()) : new ElementRef(
                        ElementRef.Kind.CONTRACT_CHANNEL, null, message.link().contract(), message.link().contract());
                basis = message.link().basis().label();
            } else {
                final String normalized = ProcessVersions.normalized(message.name());
                final ExportedSystem.ContractChannelDetail contract = contracts.stream().filter(detail ->
                    detail.messages().stream().anyMatch(name -> ProcessVersions.normalized(name).equals(normalized)))
                    .findFirst().orElse(null);
                if (contract != null && !normalized.isEmpty()) {
                    channel = new ElementRef(ElementRef.Kind.CONTRACT_CHANNEL, null, contract.key(),
                        contract.title() == null || contract.title().isBlank() ? contract.name() : contract.title());
                    basis = MessageLink.Basis.NAME.label();
                }
            }
            rows.add(new View.ProcessMessageRow(message.name(), steps(application, entry, message.elements()),
                message.waits(), message.external(), types(application, message.senders()), channel, basis));
        }
        return rows;
    }

    private static List<ElementRef> steps(final String application, final ProcessEntry entry,
            final List<String> elements) {
        return elements.stream().map(element -> new ElementRef(ElementRef.Kind.PROCESS_STEP, application,
            entry.key() + "#" + element, entry.process().element(element).map(ProcessElement::label)
                .orElse(element))).toList();
    }

    private static List<ElementRef> types(final String application, final List<String> code) {
        return code.stream().map(name -> name.contains("#") ? name.substring(0, name.indexOf('#')) : name)
            .distinct().map(type -> ElementRef.type(application, type)).toList();
    }

    /** Elements of the process by identifier, code as {@code Type#method}. */
    private static List<ElementRef> mixed(final String application, final ProcessEntry entry,
            final List<String> writers) {
        final List<ElementRef> result = new ArrayList<>();
        writers.stream().filter(writer -> entry.process().element(writer).isPresent())
            .forEach(writer -> result.addAll(steps(application, entry, List.of(writer))));
        result.addAll(types(application, writers.stream().filter(writer -> entry.process().element(writer)
            .isEmpty()).toList()));
        return result;
    }

    /**
     * One step of the leading version of a process with the chains of its performers into the use cases.
     *
     * @param loaded  the application with its export
     * @param id      the key of the process
     * @param element the identifier of the element
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown process or element
     */
    static View.ProcessStep step(final LoadedApplication loaded, final String id, final String element) {
        return step(loaded, id, element, List.of());
    }

    /**
     * One step of the leading version of a process with the chains of its performers into the use cases.
     *
     * @param loaded    the application with its export
     * @param id        the key of the process
     * @param element   the identifier of the element
     * @param stepCalls the other systems the steps of the processes of the application call
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown process or element
     */
    static View.ProcessStep step(final LoadedApplication loaded, final String id, final String element,
            final List<StepCall> stepCalls) {
        final ProcessFacts facts = loaded.model().views().processes().withStepCalls(stepCalls);
        final Choice choice = choose(facts, id, loaded.name());
        final ProcessEntry entry = choice.entry();
        final String application = loaded.name();
        final ProcessElement shown = choice.version().process().element(element).orElseThrow(() ->
            new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown step " + element + " of process "
                + entry.key() + " of " + application));
        final View.ProcessElementRow row = elementRow(facts, entry, choice.version().model(), shown, application);
        final List<View.StepChain> chains = facts.bindings(entry.key(), element).stream()
            .filter(binding -> binding.application().isEmpty() || binding.application().equals(application))
            .map(binding -> chain(loaded, binding.performer().type().qualifiedName(), binding.performer().method(),
                binding.performer().line()))
            .toList();
        return new View.ProcessStep(row.ref(), ref(application, entry), row, chains);
    }

    /**
     * The performers of an application with the steps they perform, and the open ones with a proposal.
     *
     * @param loaded the application with its export
     * @return the view
     */
    static View.Performers performers(final LoadedApplication loaded) {
        final ProcessFacts facts = loaded.model().views().processes();
        final String application = loaded.name();
        final List<View.PerformerRow> rows = new ArrayList<>();
        for (final Performer performer : facts.code().performers()) {
            final String type = performer.type().qualifiedName();
            final List<ElementRef> steps = facts.performedBy(performer.type()).stream()
                .filter(binding -> binding.performer().method().equals(performer.method()))
                .map(binding -> new ElementRef(ElementRef.Kind.PROCESS_STEP, application, binding.process() + "#"
                    + binding.element(), facts.label(binding.process(), binding.element())))
                .distinct().toList();
            rows.add(new View.PerformerRow(ElementRef.type(application, type), performer.method(), performer.line(),
                performer.workType().value(), performer.workType().source().label(), steps,
                StepConsequence.of(type, loaded.model().views().useCases()).useCases()
                    .stream().map(useCase -> ElementRef.useCase(application, useCase)).toList()));
        }
        final List<OpenPerformer> open = facts.code().openPerformers();
        return new View.Performers(ElementRef.application(application), rows, open.stream()
            .map(performer -> new View.OpenPerformerRow(ElementRef.type(application,
                performer.type().qualifiedName()), performer.method(), performer.file(), performer.line(),
                performer.reason())).toList(), WorkerProposal.lines(open));
    }

    /** What a performer leads to, from the views of the use cases and the relations of its code. */
    private static View.StepChain chain(final LoadedApplication loaded, final String performer, final String method,
            final int line) {
        final String application = loaded.name();
        final StepConsequence consequence = StepConsequence.of(performer, loaded.model().views().useCases(),
            loaded.model().relations(), loaded.model().edgesOrEmpty(),
            loaded.model().views().processes().sentBy(performer));
        return new View.StepChain(ElementRef.type(application, performer), method, line, consequence.useCases()
            .stream().map(useCase -> ElementRef.useCase(application, useCase)).toList(), consequence.ports().stream()
            .map(port -> ElementRef.type(application, port)).toList(), consequence.adapters().stream()
            .map(adapter -> ElementRef.type(application, adapter)).toList(), consequence.endpoints().stream()
            .map(WorkspaceIndex::target).distinct().toList());
    }

    /** An element of a version of a process with its work type, performers and code. */
    private static View.ProcessElementRow elementRow(final ProcessFacts facts, final ProcessEntry entry,
            final ProcessModel model, final ProcessElement element, final String application) {
        return new View.ProcessElementRow(new ElementRef(ElementRef.Kind.PROCESS_STEP, application,
            entry.key() + "#" + element.id(), element.label()), element.kind().label(), event(element),
            element.work().workType(), element.work().companions().stream().map(companion ->
                (companion.eventType() == null ? "" : companion.eventType() + ": ") + companion.workType())
                .toList(), facts.bindings(entry.key(), element.id()).stream().map(binding ->
                    new View.ProcessPerformerRow(ElementRef.type(binding.application().isEmpty() ? application
                        : binding.application(), binding.performer().type().qualifiedName()),
                        binding.performer().method(), binding.application().isEmpty() ? application
                            : binding.application(), binding.typeSource().label(), binding.performer().line(),
                        binding.performer().workType().constantOwner().map(owner -> ElementRef.type(
                            binding.application().isEmpty() ? application : binding.application(), owner))
                            .orElse(null))).toList(),
            model.line(element.id()).orElse(0), details(element, model), needsCode(element),
            facts.codeOf(model, element).stream().map(use -> use.type().qualifiedName()).distinct()
                .map(type -> ElementRef.type(application, type)).toList(),
            element.calledProcess() == null ? null : facts.holder(element.calledProcess()).map(holder ->
                new ElementRef(ElementRef.Kind.PROCESS, holder.application() == null ? application
                    : holder.application(), holder.key(), holder.key())).orElse(null),
            facts.stepCalls(entry.key(), element.id()).stream().map(ProcessViews::callRow).toList());
    }

    /**
     * Another system a step calls: the application or external system, the offered interface of an application or
     * the channel, and the client of the calling application.
     */
    private static View.ProcessCallRow callRow(final StepCall call) {
        final ElementRef participant = call.application() ? ElementRef.application(call.participant())
            : new ElementRef(ElementRef.Kind.EXTERNAL, null, call.participant(), call.participant());
        final ElementRef target;
        if (call.target().isEmpty()) {
            target = null;
        } else if (call.channel()) {
            target = new ElementRef(ElementRef.Kind.CHANNEL, null, call.target(), call.target());
        } else {
            target = call.application() ? new ElementRef(ElementRef.Kind.INTERFACE, call.participant(), call.target(),
                call.targetName()) : null;
        }
        final ElementRef client = call.client().isEmpty() ? null : new ElementRef(ElementRef.Kind.INTERFACE,
            call.caller(), call.client(), call.client().substring(call.client().lastIndexOf('.') + 1));
        return new View.ProcessCallRow(participant, target, client, call.label());
    }

    /**
     * The text of a version of a process model, read from the copy next to the export.
     *
     * @param loaded the application with its export
     * @param id     the key of the process, optionally with {@code @number} of a version
     * @param files  reads the copy
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} if the process, the version or the
     *                          copy is unknown
     */
    static View.ProcessModelText model(final LoadedApplication loaded, final String id, final TextFilePort files) {
        final Choice choice = choose(loaded.model().views().processes(), id, loaded.name());
        final Path export = loaded.exportFile();
        final String copy = ProcessFacts.copyPath(choice.entry().key(), choice.number() - 1);
        final String text = export == null ? null : files.read(export.toAbsolutePath().getParent().resolve(copy))
            .orElse(null);
        if (text == null) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown copy of the process model "
                + copy + " of " + loaded.name());
        }
        return new View.ProcessModelText(ref(loaded.name(), choice.entry()), choice.number(), text);
    }

    /** A process and one of its versions, chosen by {@code key} or {@code key@number}. */
    private record Choice(ProcessEntry entry, ProcessVersion version, int number) {
    }

    private static Choice choose(final ProcessFacts facts, final String id, final String application) {
        final int at = id.lastIndexOf('@');
        final String key = at < 0 ? id : id.substring(0, at);
        final ProcessEntry entry = facts.entry(key).orElseThrow(() -> new DddlensException(
            DddlensException.UNKNOWN_REFERENCE, "Unknown process " + key + " of " + application));
        int number = 1;
        if (at >= 0) {
            try {
                number = Integer.parseInt(id.substring(at + 1));
            } catch (final NumberFormatException e) {
                number = 0;
            }
        }
        if (number < 1 || number > entry.versions().size()) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown version " + id + " of "
                + application);
        }
        return new Choice(entry, entry.versions().get(number - 1), number);
    }

    private static ElementRef ref(final String application, final ProcessEntry entry) {
        return new ElementRef(ElementRef.Kind.PROCESS, application, entry.key(), entry.process().label());
    }

    private static boolean needsCode(final ProcessElement element) {
        return element.work().workType() != null || !element.work().companions().isEmpty();
    }

    private static String event(final ProcessElement element) {
        return element.kind().event() && element.eventDefinition() != null
            && element.eventDefinition() != EventDefinition.NONE
            ? element.eventDefinition().name().toLowerCase(Locale.ROOT) : null;
    }

    private static List<String> details(final ProcessElement element, final ProcessModel model) {
        final List<String> parts = new ArrayList<>();
        if (element.calledProcess() != null) {
            parts.add("→ " + element.calledProcess());
        }
        if (element.decision() != null) {
            parts.add("DMN " + element.decision());
        }
        if (element.message() != null) {
            parts.add("✉ " + model.message(element.message()).map(message -> message.name() == null ? message.id()
                : message.name()).orElse(element.message()));
        }
        if (element.error() != null) {
            parts.add("⚡ " + model.error(element.error()).map(error -> error.code() == null ? error.id()
                : error.code()).orElse(element.error()));
        }
        if (element.timer() != null) {
            parts.add("⏱ " + element.timer().expression());
        }
        if (element.attachedTo() != null) {
            parts.add("@ " + element.attachedTo());
        }
        return parts;
    }

    /** An end of a message flow: a pool or an element, by its name. */
    private static String end(final ProcessModel model, final Process process, final String id) {
        return model.participants().stream().filter(participant -> participant.id().equals(id)).findFirst()
            .map(participant -> participant.name() == null ? participant.id() : participant.name())
            .or(() -> process.element(id).map(ProcessElement::label)).orElse(id);
    }

    /** The findings about processes that name the process. */
    private static List<String> findings(final LoadedApplication loaded, final ProcessEntry entry) {
        final String label = entry.process().label();
        return loaded.model().findings().stream().filter(finding -> CODES.contains(finding.code()))
            .map(ExportedFinding::message).filter(message -> message != null && (message.contains(label)
                || message.contains(entry.key()))).toList();
    }
}
