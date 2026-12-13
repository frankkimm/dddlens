package de.kimmlingen.dddlens.adapter.out.bpmn;

import de.kimmlingen.dddlens.adapter.out.bpmn.XmlTree.Node;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.EventDefinition;
import de.kimmlingen.dddlens.domain.process.Process;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.ProcessParts.MessageFlow;
import de.kimmlingen.dddlens.domain.process.ProcessParts.Participant;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessError;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessFlow;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessMessage;
import de.kimmlingen.dddlens.domain.process.Timer;
import de.kimmlingen.dddlens.spi.ProcessModelExtension;
import de.kimmlingen.dddlens.spi.ProcessModelExtension.ExtensionElement;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.xml.stream.XMLStreamException;

/**
 * Reads a BPMN 2.0 file into a process model: processes with their elements and flows, the participants and message
 * flows of a collaboration, messages and errors, and whether the file carries a layout. The extension elements of the
 * engines go to the dialects that name their namespaces; what nobody reads stays out.
 */
public final class BpmnModelReader {

    /** Namespace of the model elements of BPMN 2.0. */
    public static final String MODEL = "http://www.omg.org/spec/BPMN/20100524/MODEL";

    /** Namespace of the layout of BPMN 2.0. */
    public static final String DI = "http://www.omg.org/spec/BPMN/20100524/DI";

    /** Largest file read, in bytes. */
    static final int MAX_SIZE = 32 * 1024 * 1024;

    private static final Map<String, ElementKind> KINDS = Map.ofEntries(
        Map.entry("task", ElementKind.TASK),
        Map.entry("serviceTask", ElementKind.SERVICE_TASK),
        Map.entry("userTask", ElementKind.USER_TASK),
        Map.entry("sendTask", ElementKind.SEND_TASK),
        Map.entry("receiveTask", ElementKind.RECEIVE_TASK),
        Map.entry("scriptTask", ElementKind.SCRIPT_TASK),
        Map.entry("businessRuleTask", ElementKind.BUSINESS_RULE_TASK),
        Map.entry("manualTask", ElementKind.MANUAL_TASK),
        Map.entry("exclusiveGateway", ElementKind.GATEWAY_EXCLUSIVE),
        Map.entry("parallelGateway", ElementKind.GATEWAY_PARALLEL),
        Map.entry("inclusiveGateway", ElementKind.GATEWAY_INCLUSIVE),
        Map.entry("eventBasedGateway", ElementKind.GATEWAY_EVENT_BASED),
        Map.entry("complexGateway", ElementKind.GATEWAY_COMPLEX),
        Map.entry("startEvent", ElementKind.START_EVENT),
        Map.entry("intermediateCatchEvent", ElementKind.INTERMEDIATE_CATCH_EVENT),
        Map.entry("intermediateThrowEvent", ElementKind.INTERMEDIATE_THROW_EVENT),
        Map.entry("boundaryEvent", ElementKind.BOUNDARY_EVENT),
        Map.entry("endEvent", ElementKind.END_EVENT),
        Map.entry("callActivity", ElementKind.CALL_ACTIVITY),
        Map.entry("subProcess", ElementKind.SUB_PROCESS),
        Map.entry("adHocSubProcess", ElementKind.SUB_PROCESS),
        Map.entry("transaction", ElementKind.SUB_PROCESS),
        Map.entry("textAnnotation", ElementKind.ANNOTATION));

    private static final Map<String, EventDefinition> DEFINITIONS = Map.ofEntries(
        Map.entry("messageEventDefinition", EventDefinition.MESSAGE),
        Map.entry("timerEventDefinition", EventDefinition.TIMER),
        Map.entry("errorEventDefinition", EventDefinition.ERROR),
        Map.entry("signalEventDefinition", EventDefinition.SIGNAL),
        Map.entry("escalationEventDefinition", EventDefinition.ESCALATION),
        Map.entry("conditionalEventDefinition", EventDefinition.CONDITIONAL),
        Map.entry("linkEventDefinition", EventDefinition.LINK),
        Map.entry("compensateEventDefinition", EventDefinition.COMPENSATION),
        Map.entry("cancelEventDefinition", EventDefinition.CANCEL),
        Map.entry("terminateEventDefinition", EventDefinition.TERMINATE));

    private final List<ProcessModelExtension> dialects;

    /**
     * Creates the reader.
     *
     * @param dialects the dialects of the engines
     */
    public BpmnModelReader(final List<ProcessModelExtension> dialects) {
        this.dialects = List.copyOf(dialects);
    }

    /**
     * A model that could not be read.
     */
    public static final class UnreadableModelException extends Exception {

        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param message why
         * @param cause   the cause or {@code null}
         */
        UnreadableModelException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Reads a file.
     *
     * @param origin  application and source the file belongs to
     * @param path    path of the file as shown
     * @param content bytes of the file
     * @return the model
     * @throws UnreadableModelException if the file is no well-formed BPMN 2.0 document
     */
    public ProcessModel read(final ProcessModel.Origin origin, final String path, final byte[] content)
            throws UnreadableModelException {
        if (content.length > MAX_SIZE) {
            throw new UnreadableModelException("larger than " + MAX_SIZE / (1024 * 1024) + " MB", null);
        }
        final Node root;
        try {
            root = XmlTree.read(content);
        } catch (final XMLStreamException e) {
            final String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            throw new UnreadableModelException(message.replaceAll("\\s+", " ").strip(), e);
        }
        if (!MODEL.equals(root.namespace()) || !"definitions".equals(root.name())) {
            throw new UnreadableModelException("no BPMN 2.0 definitions", null);
        }
        final List<String> notes = new ArrayList<>();
        final Consumer<String> note = text -> {
            if (!notes.contains(text)) {
                notes.add(text);
            }
        };
        final List<Process> processes = new ArrayList<>();
        final List<Participant> participants = new ArrayList<>();
        final List<MessageFlow> messageFlows = new ArrayList<>();
        final List<ProcessMessage> messages = new ArrayList<>();
        final List<ProcessError> errors = new ArrayList<>();
        boolean layout = false;
        for (final Node child : root.children()) {
            if (DI.equals(child.namespace()) && "BPMNDiagram".equals(child.name())) {
                layout |= hasShapes(child);
                continue;
            }
            if (!MODEL.equals(child.namespace())) {
                continue;
            }
            try {
                switch (child.name()) {
                    case "process" -> processes.add(process(child, note));
                    case "collaboration" -> collaboration(child, participants, messageFlows);
                    case "message" -> messages.add(message(child, note));
                    case "error" -> errors.add(new ProcessError(child.attribute("id"), child.attribute("name"),
                        child.attribute("errorCode")));
                    default -> {
                        // signals, escalations, data stores and further definitions carry nothing dddlens shows
                    }
                }
            } catch (final IllegalArgumentException e) {
                throw new UnreadableModelException(e.getMessage() + " (line " + child.line() + ")", e);
            }
        }
        blackBoxes(processes, participants);
        if (processes.stream().noneMatch(Process::executable)) {
            note.accept("no executable process");
        }
        if (!layout) {
            note.accept("no layout, the picture is laid out by dddlens");
        }
        final Map<String, Integer> lines = new HashMap<>();
        lines(root, lines);
        return new ProcessModel(origin, path, processes, participants, messageFlows, messages, errors, layout, notes,
            new String(content, StandardCharsets.UTF_8), lines);
    }

    /** The line of the start tag of each model element with an identifier; the first one counts. */
    private static void lines(final Node node, final Map<String, Integer> lines) {
        if (MODEL.equals(node.namespace()) && node.attribute("id") != null) {
            lines.putIfAbsent(node.attribute("id"), node.line());
        }
        node.children().forEach(child -> lines(child, lines));
    }

    /**
     * Pools drawn as black boxes: a modeller often lets a participant refer to an empty process that is not executable.
     * Such a participant stands for a partner outside the model, like one without process; the empty process is no
     * process of the model.
     */
    private static void blackBoxes(final List<Process> processes, final List<Participant> participants) {
        final Set<String> empty = new HashSet<>();
        for (final Process process : processes) {
            if (!process.executable() && process.elements().isEmpty() && process.flows().isEmpty()
                && participants.stream().anyMatch(participant -> process.id().equals(participant.processRef()))) {
                empty.add(process.id());
            }
        }
        if (empty.isEmpty()) {
            return;
        }
        processes.removeIf(process -> empty.contains(process.id()));
        participants.replaceAll(participant -> empty.contains(participant.processRef())
            ? new Participant(participant.id(), participant.name(), null) : participant);
    }

    private static boolean hasShapes(final Node diagram) {
        for (final Node child : diagram.children()) {
            if (DI.equals(child.namespace()) && "BPMNShape".equals(child.name()) || hasShapes(child)) {
                return true;
            }
        }
        return false;
    }

    private Process process(final Node node, final Consumer<String> note) {
        final List<ProcessElement> elements = new ArrayList<>();
        final List<ProcessFlow> flows = new ArrayList<>();
        elements(node, null, elements, flows, note);
        return new Process(node.attribute("id"), node.attribute("name"),
            "true".equalsIgnoreCase(node.attribute("isExecutable")), elements, flows);
    }

    private void elements(final Node container, final String parent, final List<ProcessElement> elements,
            final List<ProcessFlow> flows, final Consumer<String> note) {
        for (final Node child : container.children()) {
            if (!MODEL.equals(child.namespace())) {
                continue;
            }
            if ("sequenceFlow".equals(child.name())) {
                flows.add(flow(child));
                continue;
            }
            final ElementKind kind = kind(child);
            if (kind == null) {
                continue;
            }
            elements.add(element(child, kind, parent, note));
            if (kind == ElementKind.SUB_PROCESS || kind == ElementKind.EVENT_SUB_PROCESS) {
                elements(child, child.attribute("id"), elements, flows, note);
            }
        }
    }

    private static ElementKind kind(final Node node) {
        if ("subProcess".equals(node.name()) && "true".equalsIgnoreCase(node.attribute("triggeredByEvent"))) {
            return ElementKind.EVENT_SUB_PROCESS;
        }
        return KINDS.get(node.name());
    }

    private ProcessFlow flow(final Node node) {
        final Node condition = node.child(MODEL, "conditionExpression");
        final String expression = condition == null ? null : condition.text();
        final Set<String> variables = new LinkedHashSet<>();
        if (expression != null) {
            dialects.forEach(dialect -> variables.addAll(dialect.variables(expression)));
        }
        return new ProcessFlow(node.attribute("id"), node.attribute("sourceRef"), node.attribute("targetRef"),
            node.attribute("name"), expression, variables);
    }

    private ProcessElement element(final Node node, final ElementKind kind, final String parent,
            final Consumer<String> note) {
        final String name = kind == ElementKind.ANNOTATION ? annotation(node) : node.attribute("name");
        EventDefinition definition = EventDefinition.NONE;
        Timer timer = null;
        String message = node.attribute("messageRef");
        String error = null;
        for (final Node child : node.children()) {
            final EventDefinition found = MODEL.equals(child.namespace()) ? DEFINITIONS.get(child.name()) : null;
            if (found == null) {
                continue;
            }
            definition = found;
            switch (found) {
                case MESSAGE -> message = child.attribute("messageRef");
                case ERROR -> error = child.attribute("errorRef");
                case TIMER -> timer = timer(child);
                default -> {
                    // the other definitions carry no reference dddlens follows
                }
            }
        }
        final ProcessElement read = new ProcessElement(node.attribute("id"), name, kind, definition, parent,
            node.attribute("attachedToRef"), null, timer, kind == ElementKind.CALL_ACTIVITY
                ? node.attribute("calledElement") : null, null, message, error, null, null);
        return extended(read, node.child(MODEL, "extensionElements"), note);
    }

    private static String annotation(final Node node) {
        final Node text = node.child(MODEL, "text");
        return text == null ? null : text.text();
    }

    private static Timer timer(final Node definition) {
        for (final String child : List.of("timeDate", "timeDuration", "timeCycle")) {
            final Node found = definition.child(MODEL, child);
            if (found != null) {
                final Timer.Kind kind = switch (child) {
                    case "timeDate" -> Timer.Kind.DATE;
                    case "timeDuration" -> Timer.Kind.DURATION;
                    default -> Timer.Kind.CYCLE;
                };
                return new Timer(kind, found.text());
            }
        }
        return null;
    }

    private ProcessElement extended(final ProcessElement element, final Node extensions,
            final Consumer<String> note) {
        ProcessElement result = element;
        if (extensions == null) {
            return result;
        }
        for (final ProcessModelExtension dialect : dialects) {
            final List<ExtensionElement> own = own(dialect, extensions);
            if (!own.isEmpty()) {
                result = dialect.read(result, own, text -> note.accept(element.id() + ": " + text));
            }
        }
        return result;
    }

    private ProcessMessage message(final Node node, final Consumer<String> note) {
        ProcessMessage result = new ProcessMessage(node.attribute("id"), node.attribute("name"), null);
        final Node extensions = node.child(MODEL, "extensionElements");
        if (extensions != null) {
            for (final ProcessModelExtension dialect : dialects) {
                final List<ExtensionElement> own = own(dialect, extensions);
                if (!own.isEmpty()) {
                    final ProcessMessage current = result;
                    result = dialect.readMessage(current, own, text -> note.accept(current.id() + ": " + text));
                }
            }
        }
        return result;
    }

    private static List<ExtensionElement> own(final ProcessModelExtension dialect, final Node extensions) {
        final Set<String> namespaces = dialect.namespaces();
        return extensions.children().stream().filter(child -> namespaces.contains(child.namespace()))
            .map(BpmnModelReader::extension).toList();
    }

    private static ExtensionElement extension(final Node node) {
        return new ExtensionElement(node.namespace(), node.name(), node.attributes(), node.text(),
            node.children().stream().map(BpmnModelReader::extension).toList());
    }

    private static void collaboration(final Node node, final List<Participant> participants,
            final List<MessageFlow> messageFlows) {
        for (final Node child : node.children()) {
            if (!MODEL.equals(child.namespace())) {
                continue;
            }
            if ("participant".equals(child.name())) {
                participants.add(new Participant(child.attribute("id"), child.attribute("name"),
                    child.attribute("processRef")));
            } else if ("messageFlow".equals(child.name())) {
                messageFlows.add(new MessageFlow(child.attribute("id"), child.attribute("sourceRef"),
                    child.attribute("targetRef"), child.attribute("name"), child.attribute("messageRef")));
            }
        }
    }
}
