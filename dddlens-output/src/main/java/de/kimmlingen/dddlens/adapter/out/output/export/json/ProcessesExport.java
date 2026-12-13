package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.EventDefinition;
import de.kimmlingen.dddlens.domain.process.Process;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.OpenPerformer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessDeployment;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.MessageLink;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessVersion;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.StepBinding;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.ProcessParts.MessageFlow;
import de.kimmlingen.dddlens.domain.process.ProcessParts.Participant;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessError;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessFlow;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessMessage;
import de.kimmlingen.dddlens.domain.process.Timer;
import de.kimmlingen.dddlens.domain.process.Work;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * The BPMN processes of an application in the model export, and their reading back for the web UI and the
 * comparison. Each process lists its versions with their elements; the model files lie next to the export under
 * {@link #file(String, int)}.
 *
 * @param processes      the processes with their versions, elements and bindings, sorted by key
 * @param performers     the performers of the code
 * @param openPerformers registrations whose work type cannot be told
 * @param deployments    deployments of models in the code
 * @param uses           further uses of processes in the code
 * @param unusedPatterns patterns of the configuration that matched nothing
 * @param messageLinks   messages of the processes connected to channels
 * @param sends          per performer the channels its code sends on
 * @param called         processes call activities start that another application of the workspace holds
 */
@JsonPropertyOrder({"processes", "performers", "openPerformers", "deployments", "uses", "unusedPatterns", "messageLinks",
    "sends", "called"})
record ProcessesExport(List<ProcessExport> processes, List<PerformerExport> performers,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<OpenPerformerExport> openPerformers,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<DeploymentExport> deployments,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<UseExport> uses,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> unusedPatterns,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<MessageLinkExport> messageLinks,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<SendsExport> sends,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<CalledExport> called) {

    /**
     * The file of a version of a process next to the export.
     *
     * @param key   key of the process
     * @param index position of the version, 0 for the leading one
     * @return the path relative to the output folder, e.g. {@code processes/order.bpmn} or
     *         {@code processes/order@2.bpmn}
     */
    static String file(final String key, final int index) {
        return ProcessFacts.copyPath(key, index);
    }

    /**
     * Creates the export; {@code null} for an application without processes, so the field is left out.
     *
     * @param facts the processes of the application
     * @return the export or {@code null}
     */
    static ProcessesExport of(final ProcessFacts facts) {
        if (facts == null || facts.empty()) {
            return null;
        }
        final ProcessCode code = facts.code();
        return new ProcessesExport(facts.entries().stream().map(entry -> process(facts, entry)).toList(),
            code.performers().stream().map(PerformerExport::of).toList(),
            code.openPerformers().stream().map(open -> new OpenPerformerExport(open.type().qualifiedName(),
                open.method(), blank(open.file()), open.line() > 0 ? open.line() : null, open.reason())).toList(),
            code.deployments().stream().map(deployment -> new DeploymentExport(deployment.type() == null ? null
                : deployment.type().qualifiedName(), deployment.resources(), deployment.processIds(),
                deployment.source().label())).toList(),
            code.uses().stream().map(use -> new UseExport(use.type().qualifiedName(), use.method(),
                use.kind().name().toLowerCase(Locale.ROOT).replace('_', '-'), use.value(), use.source().label()))
                .toList(), code.unusedPatterns(), facts.messages().stream().map(link -> new MessageLinkExport(
                    link.process(), link.message(), link.channel(), link.contract(), link.basis().label())).toList(),
            facts.sends().stream().map(sent -> new SendsExport(sent.performer(), sent.channels())).toList(),
            facts.called().stream().map(other -> new CalledExport(other.process(), other.application(), other.key()))
                .toList());
    }

    /**
     * Copies of the texts of every version of each process, under the paths the export names.
     *
     * @param facts the processes
     * @return one document per version with a text; empty without processes
     */
    static List<Document> copies(final ProcessFacts facts) {
        final List<Document> copies = new ArrayList<>();
        if (facts == null) {
            return copies;
        }
        for (final ProcessEntry entry : facts.entries()) {
            final List<ProcessVersion> all = entry.versions();
            for (int index = 0; index < all.size(); index++) {
                final String text = all.get(index).model().text();
                if (!text.isEmpty()) {
                    copies.add(new Document(file(entry.key(), index), text));
                }
            }
        }
        return copies;
    }

    private static ProcessExport process(final ProcessFacts facts, final ProcessEntry entry) {
        final List<VersionExport> versions = new ArrayList<>();
        final List<ProcessVersion> all = entry.versions();
        for (int index = 0; index < all.size(); index++) {
            versions.add(version(facts, entry.key(), all.get(index), file(entry.key(), index)));
        }
        return new ProcessExport(entry.key(), entry.process().name(), entry.process().executable(), entry.deployed(),
            entry.deployedBy(), entry.differences(), versions);
    }

    private static VersionExport version(final ProcessFacts facts, final String key, final ProcessVersion version,
            final String file) {
        final ProcessModel model = version.model();
        final Process process = version.process();
        return new VersionExport(model.path(), model.origin().application(), model.origin().source(), file,
            version.deployed(), model.hasLayout(), model.notes(),
            process.elements().stream().map(element -> ElementExport.of(element, model,
                facts.bindings(key, element.id()))).toList(),
            process.flows().stream().map(flow -> new FlowExport(flow.id(), flow.source(), flow.target(),
                flow.name(), flow.condition(), model.line(flow.id()).orElse(null))).toList(),
            model.participants().stream().map(participant -> new ParticipantExport(participant.id(),
                participant.name(), participant.processRef(), model.line(participant.id()).orElse(null))).toList(),
            model.messageFlows().stream().map(flow -> new MessageFlowExport(flow.id(), flow.source(), flow.target(),
                flow.name(), flow.message(), model.line(flow.id()).orElse(null))).toList(),
            model.messages().stream().map(message -> new MessageExport(message.id(), message.name(),
                message.correlation(), model.line(message.id()).orElse(null))).toList(),
            model.errors().stream().map(error -> new ErrorExport(error.id(), error.name(), error.code(),
                model.line(error.id()).orElse(null))).toList());
    }

    private static String blank(final String text) {
        return text == null || text.isBlank() ? null : text;
    }

    /**
     * A process with its versions.
     *
     * @param id          key: the identifier of the process
     * @param name        name for people
     * @param executable  executable or not
     * @param deployed    deployed by an analysed application
     * @param deployedBy  the applications that deploy it
     * @param differences steps only in some versions
     * @param versions    the versions, the leading one first
     */
    @JsonPropertyOrder({"id", "name", "executable", "deployed", "deployedBy", "differences", "versions"})
    record ProcessExport(String id, @JsonInclude(JsonInclude.Include.NON_NULL) String name, boolean executable,
            boolean deployed, @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> deployedBy,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> differences, List<VersionExport> versions) {
    }

    /**
     * A version of a process: the model file it lies in and its content.
     *
     * @param path         path of the model in its origin
     * @param application  application the model belongs to
     * @param source       further source of models; left out for the code of the application
     * @param file         copy of the model next to the export
     * @param deployed     deployed or not
     * @param layout       {@code true} if the model carries a drawing
     * @param notes        what the model leaves open
     * @param elements     elements in the order of the model
     * @param flows        sequence flows
     * @param participants participants of the collaboration
     * @param messageFlows message flows of the collaboration
     * @param messages     declared messages
     * @param errors       declared errors
     */
    @JsonPropertyOrder({"path", "application", "source", "file", "deployed", "layout", "notes", "elements", "flows",
        "participants", "messageFlows", "messages", "errors"})
    record VersionExport(String path, String application, @JsonInclude(JsonInclude.Include.NON_NULL) String source,
            String file, boolean deployed, boolean layout,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> notes, List<ElementExport> elements,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FlowExport> flows,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ParticipantExport> participants,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<MessageFlowExport> messageFlows,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<MessageExport> messages,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ErrorExport> errors) {
    }

    /**
     * An element of a process.
     *
     * @param id              identifier
     * @param name            name for people
     * @param kind            kind, e.g. {@code service-task}
     * @param eventDefinition what an event waits for or throws
     * @param parent          part of the process it lies in
     * @param attachedTo      task a boundary event is attached to
     * @param workType        work type it hands to code
     * @param dynamic         {@code true} if the work type is known only at run time
     * @param retries         retries as written
     * @param companions      further work types, e.g. of listeners
     * @param assignment      who is responsible for a step of a person
     * @param timer           time an event waits for
     * @param calledProcess   process a call activity starts
     * @param decision        decision a business rule task evaluates
     * @param message         message of an event or task
     * @param error           error of an event
     * @param reads           variables it reads
     * @param writes          variables it writes
     * @param line            line of its start tag in the model file
     * @param bindings        the performers bound to it
     */
    @JsonPropertyOrder({"id", "name", "kind", "eventDefinition", "parent", "attachedTo", "workType", "dynamic",
        "retries", "companions", "assignment", "timer", "calledProcess", "decision", "message", "error", "reads",
        "writes", "line", "bindings"})
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    record ElementExport(String id, String name, String kind, String eventDefinition, String parent,
            String attachedTo, String workType, Boolean dynamic, String retries, List<CompanionExport> companions,
            Map<String, String> assignment, Map<String, String> timer, String calledProcess, String decision,
            String message, String error, Set<String> reads, Set<String> writes, Integer line,
            List<BindingExport> bindings) {

        static ElementExport of(final ProcessElement element, final ProcessModel model,
                final List<StepBinding> bindings) {
            final Work work = element.work();
            final Map<String, String> assignment = new LinkedHashMap<>();
            if (work.assignment() != null) {
                put(assignment, "assignee", work.assignment().assignee());
                put(assignment, "candidateGroups", work.assignment().candidateGroups());
                put(assignment, "candidateUsers", work.assignment().candidateUsers());
            }
            final Map<String, String> timer = new LinkedHashMap<>();
            if (element.timer() != null) {
                timer.put("kind", element.timer().kind().name().toLowerCase(Locale.ROOT));
                timer.put("expression", element.timer().expression());
            }
            return new ElementExport(element.id(), element.name(), element.kind().label(),
                element.eventDefinition() == EventDefinition.NONE ? null
                    : element.eventDefinition().name().toLowerCase(Locale.ROOT), element.parent(),
                element.attachedTo(), work.workType(), work.dynamic() ? Boolean.TRUE : null, work.retries(),
                work.companions().stream().map(companion -> new CompanionExport(companion.eventType(),
                    companion.workType())).toList(), assignment, timer, element.calledProcess(), element.decision(),
                element.message(), element.error(), element.reads(), element.writes(),
                model.line(element.id()).orElse(null), bindings.stream().map(BindingExport::of).toList());
        }

        private static void put(final Map<String, String> map, final String key, final String value) {
            if (value != null) {
                map.put(key, value);
            }
        }
    }

    /**
     * A further work type of a step.
     *
     * @param eventType when it runs
     * @param workType  its work type
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record CompanionExport(String eventType, String workType) {
    }

    /**
     * A performer bound to an element.
     *
     * @param application application of the performer
     * @param type        class
     * @param method      method
     * @param line        first line of the method; 0 if unknown
     * @param workType    work type as the code names it
     * @param typeSource  how the code names it
     * @param constant    constant holding the work type, if known
     * @param origin      what binds them
     */
    @JsonPropertyOrder({"application", "type", "method", "line", "workType", "typeSource", "constant", "origin"})
    record BindingExport(String application, String type, @JsonInclude(JsonInclude.Include.NON_EMPTY) String method,
            @JsonInclude(JsonInclude.Include.NON_DEFAULT) int line, String workType, String typeSource,
            @JsonInclude(JsonInclude.Include.NON_NULL) String constant, String origin) {

        static BindingExport of(final StepBinding binding) {
            return new BindingExport(binding.application(), binding.performer().type().qualifiedName(),
                binding.performer().method(), binding.performer().line(), binding.performer().workType().value(),
                binding.typeSource().label(), binding.performer().workType().constant(),
                binding.origin().name().toLowerCase(Locale.ROOT).replace('_', '-'));
        }
    }

    /**
     * A sequence flow.
     *
     * @param id        identifier
     * @param source    element it leaves
     * @param target    element it enters
     * @param name      name, e.g. the answer of a gateway
     * @param condition condition as written
     * @param line      line in the model file
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record FlowExport(String id, String source, String target, String name, String condition, Integer line) {
    }

    /**
     * A participant of a collaboration.
     *
     * @param id         identifier
     * @param name       name
     * @param processRef its process; left out for a pool without process
     * @param line       line in the model file
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ParticipantExport(String id, String name, String processRef, Integer line) {
    }

    /**
     * A message flow.
     *
     * @param id      identifier
     * @param source  pool or element it leaves
     * @param target  pool or element it enters
     * @param name    name
     * @param message message it carries
     * @param line    line in the model file
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MessageFlowExport(String id, String source, String target, String name, String message, Integer line) {
    }

    /**
     * A declared message.
     *
     * @param id          identifier
     * @param name        name the code sends it by
     * @param correlation correlation key as written
     * @param line        line in the model file
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record MessageExport(String id, String name, String correlation, Integer line) {
    }

    /**
     * A declared error.
     *
     * @param id   identifier
     * @param name name
     * @param code code the code throws it by
     * @param line line in the model file
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ErrorExport(String id, String name, String code, Integer line) {
    }

    /**
     * A message of a process connected to a channel.
     *
     * @param process  key of the process
     * @param message  name of the message
     * @param channel  channel of the application; {@code null} for a contract channel
     * @param contract contract channel; {@code null} for a channel
     * @param basis    {@code name} or {@code configuration}
     */
    record MessageLinkExport(String process, String message, @JsonInclude(JsonInclude.Include.NON_NULL) String channel,
            @JsonInclude(JsonInclude.Include.NON_NULL) String contract, String basis) {
    }

    /**
     * The channels the code of a performer sends on.
     *
     * @param performer qualified name of the performer
     * @param channels  names of the channels
     */
    @JsonPropertyOrder({"performer", "channels"})
    record SendsExport(String performer, List<String> channels) {
    }

    /**
     * A process a call activity starts, held by another application of the workspace.
     *
     * @param process     identifier of the process in the model
     * @param application the application holding it
     * @param key         the key of the process there
     */
    @JsonPropertyOrder({"process", "application", "key"})
    record CalledExport(String process, String application, String key) {
    }

    /**
     * A performer of the code.
     *
     * @param type       class
     * @param method     method
     * @param line       first line of the method; 0 if unknown
     * @param workType   work type
     * @param typeSource how the code names it
     * @param constant   constant holding the work type, if known
     * @param kind       {@code step}, {@code companion} or {@code jump}
     */
    @JsonPropertyOrder({"type", "method", "line", "workType", "typeSource", "constant", "kind"})
    record PerformerExport(String type, @JsonInclude(JsonInclude.Include.NON_EMPTY) String method,
            @JsonInclude(JsonInclude.Include.NON_DEFAULT) int line, String workType, String typeSource,
            @JsonInclude(JsonInclude.Include.NON_NULL) String constant, String kind) {

        static PerformerExport of(final Performer performer) {
            return new PerformerExport(performer.type().qualifiedName(), performer.method(), performer.line(),
                performer.workType().value(), performer.workType().source().label(),
                performer.workType().constant(), performer.kind().name().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * A registration whose work type cannot be told.
     *
     * @param type   class
     * @param method method
     * @param file   source file
     * @param line   line
     * @param reason why
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record OpenPerformerExport(String type, String method, String file, Integer line, String reason) {
    }

    /**
     * A deployment of models in the code.
     *
     * @param type       class that deploys; left out for a pattern
     * @param resources  resources or patterns of resources
     * @param processIds identifiers of deployed processes
     * @param source     how the code names them
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    record DeploymentExport(String type, List<String> resources, List<String> processIds, String source) {
    }

    /**
     * A further use of processes in the code.
     *
     * @param type   class
     * @param method method
     * @param kind   kind, e.g. {@code publishes-message}
     * @param value  message, process, error, variable or element
     * @param source how the code names it
     */
    record UseExport(String type, String method, String kind, String value, String source) {
    }

    /**
     * Reads the processes of an export back, without the texts of the models.
     *
     * @param node        the field {@code processes} of the export
     * @param application name of the application, for models without one
     * @return the processes; {@link ProcessFacts#NONE} without the field
     */
    static ProcessFacts read(final JsonNode node, final String application) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return ProcessFacts.NONE;
        }
        final List<ProcessModel> models = new ArrayList<>();
        final List<ProcessEntry> entries = new ArrayList<>();
        final List<StepBinding> bindings = new ArrayList<>();
        for (final JsonNode process : node.path("processes")) {
            final String key = process.path("id").asText();
            final List<ProcessVersion> versions = new ArrayList<>();
            for (final JsonNode version : process.path("versions")) {
                final ProcessVersion read = version(process, version, application);
                versions.add(read);
                models.add(read.model());
                if (versions.size() == 1) {
                    for (final JsonNode element : version.path("elements")) {
                        for (final JsonNode binding : element.path("bindings")) {
                            bindings.add(new StepBinding(key, element.path("id").asText(),
                                StepBinding.Origin.valueOf(binding.path("origin").asText("work-type")
                                    .toUpperCase(Locale.ROOT).replace('-', '_')), text(binding, "application"),
                                new Performer(TypeRef.of(binding.path("type").asText()), text(binding, "method"),
                                    new NamedValue(binding.path("workType").asText(), source(binding),
                                        text(binding, "constant")), null,
                                    binding.path("line").asInt(0))));
                        }
                    }
                }
            }
            if (!versions.isEmpty()) {
                entries.add(new ProcessEntry(key, versions.getFirst(), versions.subList(1, versions.size()),
                    texts(process, "differences"), texts(process, "deployedBy")));
            }
        }
        final ProcessCode code = new ProcessCode(
            list(node, "performers", performer -> new Performer(TypeRef.of(performer.path("type").asText()),
                text(performer, "method"), new NamedValue(performer.path("workType").asText(), source(performer),
                    text(performer, "constant")),
                Performer.Kind.valueOf(performer.path("kind").asText("step").toUpperCase(Locale.ROOT)),
                performer.path("line").asInt(0))),
            list(node, "deployments", deployment -> new ProcessDeployment(deployment.hasNonNull("type")
                ? TypeRef.of(deployment.path("type").asText()) : null, texts(deployment, "resources"),
                texts(deployment, "processIds"), TypeSource.valueOf(deployment.path("source").asText("literal")
                    .toUpperCase(Locale.ROOT)))),
            list(node, "uses", use -> new ProcessCodeUse(TypeRef.of(use.path("type").asText()), text(use, "method"),
                ProcessCodeUse.Kind.valueOf(use.path("kind").asText().toUpperCase(Locale.ROOT).replace('-', '_')),
                use.path("value").asText(), TypeSource.valueOf(use.path("source").asText("literal")
                    .toUpperCase(Locale.ROOT)))),
            list(node, "openPerformers", open -> new OpenPerformer(TypeRef.of(open.path("type").asText()),
                text(open, "method"), text(open, "file"), open.path("line").asInt(0), text(open, "reason"))),
            texts(node, "unusedPatterns"));
        return new ProcessFacts(models, code, entries, bindings, list(node, "messageLinks", link ->
            new MessageLink(link.path("process").asText(), link.path("message").asText(), text(link, "channel"),
                text(link, "contract"), MessageLink.Basis.valueOf(link.path("basis").asText("name")
                    .toUpperCase(Locale.ROOT)))),
            list(node, "sends", sent -> new ProcessFacts.SentChannels(sent.path("performer").asText(),
                texts(sent, "channels"))),
            list(node, "called", other -> new ProcessFacts.CalledProcess(other.path("process").asText(),
                text(other, "application"), other.path("key").asText())));
    }

    private static ProcessVersion version(final JsonNode process, final JsonNode version, final String application) {
        final Map<String, Integer> lines = new LinkedHashMap<>();
        final List<ProcessElement> elements = list(version, "elements", element -> {
            line(lines, element);
            return element(element);
        });
        final List<ProcessFlow> flows = list(version, "flows", flow -> {
            line(lines, flow);
            return new ProcessFlow(flow.path("id").asText(), text(flow, "source"), text(flow, "target"),
                text(flow, "name"), text(flow, "condition"), Set.of());
        });
        final Process read = new Process(process.path("id").asText(), text(process, "name"),
            process.path("executable").asBoolean(), elements, flows);
        final ProcessModel model = new ProcessModel(new ProcessModel.Origin(version.hasNonNull("application")
            ? version.path("application").asText() : application, text(version, "source")),
            version.path("path").asText(), List.of(read),
            list(version, "participants", participant -> {
                line(lines, participant);
                return new Participant(participant.path("id").asText(), text(participant, "name"),
                    text(participant, "processRef"));
            }),
            list(version, "messageFlows", flow -> {
                line(lines, flow);
                return new MessageFlow(flow.path("id").asText(), text(flow, "source"), text(flow, "target"),
                    text(flow, "name"), text(flow, "message"));
            }),
            list(version, "messages", message -> {
                line(lines, message);
                return new ProcessMessage(message.path("id").asText(), text(message, "name"),
                    text(message, "correlation"));
            }),
            list(version, "errors", error -> {
                line(lines, error);
                return new ProcessError(error.path("id").asText(), text(error, "name"), text(error, "code"));
            }), version.path("layout").asBoolean(), texts(version, "notes"), "", lines);
        return new ProcessVersion(model, read, version.path("deployed").asBoolean());
    }

    private static ProcessElement element(final JsonNode element) {
        final JsonNode assignment = element.path("assignment");
        final Work work = new Work(text(element, "workType"), element.path("dynamic").asBoolean(false),
            text(element, "retries"), list(element, "companions", companion -> new Work.Companion(
                text(companion, "eventType"), companion.path("workType").asText())),
            assignment.isMissingNode() ? null : new Work.Assignment(text(assignment, "assignee"),
                text(assignment, "candidateGroups"), text(assignment, "candidateUsers")));
        final JsonNode timer = element.path("timer");
        return new ProcessElement(element.path("id").asText(), text(element, "name"),
            ElementKind.valueOf(element.path("kind").asText().toUpperCase(Locale.ROOT).replace('-', '_')),
            element.hasNonNull("eventDefinition") ? EventDefinition.valueOf(element.path("eventDefinition").asText()
                .toUpperCase(Locale.ROOT)) : EventDefinition.NONE, text(element, "parent"),
            text(element, "attachedTo"), work, timer.isMissingNode() ? null : new Timer(Timer.Kind.valueOf(
                timer.path("kind").asText().toUpperCase(Locale.ROOT)), timer.path("expression").asText()),
            text(element, "calledProcess"), text(element, "decision"), text(element, "message"),
            text(element, "error"), new TreeSet<>(texts(element, "reads")), new TreeSet<>(texts(element, "writes")));
    }

    private static void line(final Map<String, Integer> lines, final JsonNode node) {
        if (node.hasNonNull("line")) {
            lines.put(node.path("id").asText(), node.path("line").asInt());
        }
    }

    private static TypeSource source(final JsonNode node) {
        return TypeSource.valueOf(node.path("typeSource").asText("literal").toUpperCase(Locale.ROOT));
    }

    private static String text(final JsonNode node, final String field) {
        final JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static List<String> texts(final JsonNode node, final String field) {
        final List<String> result = new ArrayList<>();
        node.path(field).forEach(value -> result.add(value.asText()));
        return result;
    }

    private static <T> List<T> list(final JsonNode node, final String field, final Function<JsonNode, T> read) {
        final List<T> result = new ArrayList<>();
        node.path(field).forEach(value -> result.add(read.apply(value)));
        return result;
    }
}
