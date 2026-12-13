package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The processes of an application: the models read, what its code does with processes, the processes with their
 * versions and the binding of their steps to the code.
 *
 * @param models     process models read, of the code of the application and of further sources
 * @param code       what the code does with processes
 * @param entries    the processes with their versions, sorted by key
 * @param bindings   the bindings of steps to performers
 * @param messages   the messages of the processes connected to channels
 * @param sends      per performer the channels its code sends on
 * @param called     the processes call activities start that another application of the workspace holds
 * @param deliveries the environments and deliveries the application is delivered with; known after the system
 *                   overview of a workspace, not part of the export of the application
 * @param stepCalls  the other participants of the system the steps reach over interfaces or channels; known after
 *                   the system overview, like the deliveries
 */
public record ProcessFacts(List<ProcessModel> models, ProcessCode code, List<ProcessEntry> entries,
        List<StepBinding> bindings, List<MessageLink> messages, List<SentChannels> sends,
        List<CalledProcess> called, List<ProcessDelivery> deliveries, List<StepCall> stepCalls) {

    /** An application without processes. */
    public static final ProcessFacts NONE = new ProcessFacts(List.of(), ProcessCode.NONE, List.of(), List.of(),
        List.of());

    /**
     * Normalises the components.
     *
     * @param models   models; {@code null} becomes empty
     * @param code     code; {@code null} becomes {@link ProcessCode#NONE}
     * @param entries  entries; {@code null} becomes empty
     * @param bindings bindings; {@code null} becomes empty
     * @param messages connected messages; {@code null} becomes empty
     * @param sends    sent channels; {@code null} becomes empty
     * @param called   processes held elsewhere; {@code null} becomes empty
     * @param deliveries deliveries of the application; {@code null} becomes empty
     * @param stepCalls  other participants the steps reach; {@code null} becomes empty
     */
    public ProcessFacts {
        models = models == null ? List.of() : List.copyOf(models);
        code = code == null ? ProcessCode.NONE : code;
        entries = entries == null ? List.of() : List.copyOf(entries);
        bindings = bindings == null ? List.of() : List.copyOf(bindings);
        messages = messages == null ? List.of() : List.copyOf(messages);
        sends = sends == null ? List.of() : List.copyOf(sends);
        called = called == null ? List.of() : List.copyOf(called);
        deliveries = deliveries == null ? List.of() : List.copyOf(deliveries);
        stepCalls = stepCalls == null ? List.of() : List.copyOf(stepCalls);
    }

    /**
     * Creates the processes without deliveries.
     *
     * @param models   models; {@code null} becomes empty
     * @param code     code; {@code null} becomes {@link ProcessCode#NONE}
     * @param entries  entries; {@code null} becomes empty
     * @param bindings bindings; {@code null} becomes empty
     * @param messages connected messages; {@code null} becomes empty
     * @param sends    sent channels; {@code null} becomes empty
     * @param called   processes held elsewhere; {@code null} becomes empty
     */
    public ProcessFacts(final List<ProcessModel> models, final ProcessCode code, final List<ProcessEntry> entries,
            final List<StepBinding> bindings, final List<MessageLink> messages, final List<SentChannels> sends,
            final List<CalledProcess> called) {
        this(models, code, entries, bindings, messages, sends, called, null, null);
    }

    /**
     * Returns these processes with the deliveries of their application.
     *
     * @param delivered the deliveries
     * @return the processes
     */
    public ProcessFacts withDeliveries(final List<ProcessDelivery> delivered) {
        return new ProcessFacts(models, code, entries, bindings, messages, sends, called, delivered, stepCalls);
    }

    /**
     * Returns these processes with the other participants of the system their steps reach.
     *
     * @param calls the calls of the steps
     * @return the processes
     */
    public ProcessFacts withStepCalls(final List<StepCall> calls) {
        return new ProcessFacts(models, code, entries, bindings, messages, sends, called, deliveries, calls);
    }

    /**
     * Returns the other participants a step reaches.
     *
     * @param process key of the process
     * @param element identifier of the step
     * @return the calls, sorted
     */
    public List<StepCall> stepCalls(final String process, final String element) {
        return stepCalls.stream().filter(call -> call.process().equals(process) && call.element().equals(element))
            .sorted().toList();
    }

    /**
     * Creates the processes without sent channels and without processes held elsewhere.
     *
     * @param models   models; {@code null} becomes empty
     * @param code     code; {@code null} becomes {@link ProcessCode#NONE}
     * @param entries  entries; {@code null} becomes empty
     * @param bindings bindings; {@code null} becomes empty
     * @param messages connected messages; {@code null} becomes empty
     */
    public ProcessFacts(final List<ProcessModel> models, final ProcessCode code, final List<ProcessEntry> entries,
            final List<StepBinding> bindings, final List<MessageLink> messages) {
        this(models, code, entries, bindings, messages, null, null);
    }

    /**
     * Creates the processes without connected messages.
     *
     * @param models   models; {@code null} becomes empty
     * @param code     code; {@code null} becomes {@link ProcessCode#NONE}
     * @param entries  entries; {@code null} becomes empty
     * @param bindings bindings; {@code null} becomes empty
     */
    public ProcessFacts(final List<ProcessModel> models, final ProcessCode code, final List<ProcessEntry> entries,
            final List<StepBinding> bindings) {
        this(models, code, entries, bindings, null);
    }

    /**
     * Returns these processes with their messages connected to channels.
     *
     * @param links the connections
     * @return the processes
     */
    public ProcessFacts withMessages(final List<MessageLink> links) {
        return new ProcessFacts(models, code, entries, bindings, links, sends, called, deliveries, stepCalls);
    }

    /**
     * Returns these processes with the channels the code of each performer sends on.
     *
     * @param sent the channels per performer
     * @return the processes
     */
    public ProcessFacts withSends(final List<SentChannels> sent) {
        return new ProcessFacts(models, code, entries, bindings, messages, sent, called, deliveries, stepCalls);
    }

    /**
     * Returns these processes bound again across a workspace, with the processes other applications hold.
     *
     * @param newBindings the bindings
     * @param elsewhere   the called processes other applications hold
     * @return the processes
     */
    public ProcessFacts rebound(final List<StepBinding> newBindings, final List<CalledProcess> elsewhere) {
        return new ProcessFacts(models, code, entries, newBindings, messages, sends, elsewhere, deliveries, stepCalls);
    }

    /**
     * Returns the channels the code of a performer sends on.
     *
     * @param performer qualified name of the performer
     * @return the names of the channels; empty if it sends on none
     */
    public List<String> sentBy(final String performer) {
        return sends.stream().filter(sent -> sent.performer().equals(performer)).findFirst()
            .map(SentChannels::channels).orElse(List.of());
    }

    /**
     * Finds where a process a call activity starts is held: in this application or in another one of the workspace.
     *
     * @param processId identifier of the called process
     * @return the application ({@code null} for this one) and the key of the process there; empty if unknown
     */
    public Optional<CalledProcess> holder(final String processId) {
        final Optional<CalledProcess> own = entries.stream().filter(entry -> entry.versions().stream()
            .anyMatch(version -> version.process().id().equals(processId))).findFirst()
            .map(entry -> new CalledProcess(processId, null, entry.key()));
        return own.isPresent() ? own : called.stream().filter(other -> other.process().equals(processId))
            .findFirst();
    }

    /**
     * Returns the connection of a message of a process.
     *
     * @param key     key of the process
     * @param message name of the message
     * @return the connection; empty if the message is not connected
     */
    public Optional<MessageLink> message(final String key, final String message) {
        return messages.stream().filter(link -> link.process().equals(key) && link.message().equals(message))
            .findFirst();
    }

    /**
     * The path of the copy of a version of a process next to the model export, for the web app.
     *
     * @param key   key of the process
     * @param index position of the version, 0 for the leading one
     * @return the path relative to the output folder, e.g. {@code processes/order.bpmn} or
     *         {@code processes/order@2.bpmn}
     */
    public static String copyPath(final String key, final int index) {
        final String name = key.replaceAll("[^A-Za-z0-9._-]", "_");
        return "processes/" + name + (index == 0 ? "" : "@" + (index + 1)) + ".bpmn";
    }

    /**
     * Tells whether the application has nothing to do with processes.
     *
     * @return {@code true} without models and without process code
     */
    public boolean empty() {
        return models.isEmpty() && code.empty();
    }

    /**
     * Finds a process by its key.
     *
     * @param key the key, the identifier of the process
     * @return the process, if the application has it
     */
    public Optional<ProcessEntry> entry(final String key) {
        return entries.stream().filter(entry -> entry.key().equals(key)).findFirst();
    }

    /**
     * Returns the bindings of an element of a process.
     *
     * @param key       key of the process
     * @param elementId identifier of the element
     * @return the bindings
     */
    public List<StepBinding> bindings(final String key, final String elementId) {
        return bindings.stream().filter(binding -> binding.process().equals(key)
            && binding.element().equals(elementId)).toList();
    }

    /**
     * Returns the steps a type performs.
     *
     * @param performer the performing type
     * @return the bindings of the steps it performs, in the order of the processes
     */
    public List<StepBinding> performedBy(final de.kimmlingen.dddlens.domain.model.TypeRef performer) {
        return bindings.stream().filter(binding -> binding.performer().type().equals(performer)).toList();
    }

    /**
     * Returns the label of an element of the leading version of a process.
     *
     * @param key       key of the process
     * @param elementId identifier of the element
     * @return its name, else its identifier
     */
    public String label(final String key, final String elementId) {
        return entry(key).flatMap(entry -> entry.process().element(elementId)).map(ProcessElement::label)
            .orElse(elementId);
    }

    /**
     * Returns the code that sends, receives or throws what an element waits for or throws: for a message the code
     * publishing or correlating it by name, for an error the code throwing its code.
     *
     * @param model   the model of the element
     * @param element the element
     * @return the uses, in the order of the code
     */
    public List<ProcessCodeUse> codeOf(final ProcessModel model, final ProcessElement element) {
        final Optional<String> message = element.message() == null ? Optional.empty()
            : model.message(element.message()).map(found -> found.name() == null ? found.id() : found.name());
        final Optional<String> error = element.error() == null ? Optional.empty()
            : model.error(element.error()).map(found -> found.code()).filter(value -> value != null);
        return code.uses().stream().filter(use -> message.isPresent() && message.get().equals(use.value())
            && (use.kind() == ProcessCodeUse.Kind.PUBLISHES_MESSAGE
                || use.kind() == ProcessCodeUse.Kind.CORRELATES_MESSAGE)
            || error.isPresent() && error.get().equals(use.value()) && use.kind() == ProcessCodeUse.Kind.THROWS_ERROR)
            .toList();
    }

    /**
     * A version of a process: the process as one model describes it.
     *
     * @param model    the model
     * @param process  the process in it
     * @param deployed {@code true} if an application deploys the model
     */
    public record ProcessVersion(ProcessModel model, Process process, boolean deployed) {

        /**
         * Validates the components.
         *
         * @param model    model; not {@code null}
         * @param process  process; not {@code null}
         * @param deployed deployed or not
         */
        public ProcessVersion {
            if (model == null || process == null) {
                throw new IllegalArgumentException("a version needs model and process");
            }
        }

        /**
         * Returns a label for the version: the path of the model with its origin if it is a further source.
         *
         * @return the label
         */
        public String label() {
            return model.origin().further() ? model.origin().source() + ": " + model.path() : model.path();
        }
    }

    /**
     * A process of an application with all its versions.
     *
     * @param key         key: the identifier of the process
     * @param leading     the version that counts, the deployed one if there is one
     * @param others      further versions, e.g. in a repository of models
     * @param differences steps only in some versions, as {@code id} or {@code id (work type)}, with the version
     * @param deployedBy  applications that deploy it, sorted
     */
    public record ProcessEntry(String key, ProcessVersion leading, List<ProcessVersion> others,
            List<String> differences, List<String> deployedBy) {

        /**
         * Validates the components.
         *
         * @param key         key; not blank
         * @param leading     leading version; not {@code null}
         * @param others      other versions; {@code null} becomes empty
         * @param differences differences; {@code null} becomes empty
         * @param deployedBy  deploying applications; {@code null} becomes empty
         */
        public ProcessEntry {
            if (key == null || key.isBlank() || leading == null) {
                throw new IllegalArgumentException("a process needs a key and a version");
            }
            others = others == null ? List.of() : List.copyOf(others);
            differences = differences == null ? List.of() : List.copyOf(differences);
            deployedBy = deployedBy == null ? List.of() : deployedBy.stream().distinct().sorted().toList();
        }

        /**
         * Returns the process of the leading version.
         *
         * @return the process
         */
        public Process process() {
            return leading.process();
        }

        /**
         * Tells whether some application deploys the process.
         *
         * @return {@code true} if deployed
         */
        public boolean deployed() {
            return leading.deployed();
        }

        /**
         * Returns all versions, the leading first.
         *
         * @return the versions
         */
        public List<ProcessVersion> versions() {
            final java.util.ArrayList<ProcessVersion> all = new java.util.ArrayList<>(List.of(leading));
            all.addAll(others);
            return List.copyOf(all);
        }
    }

    /**
     * The channels the code of a performer sends on, also through the types and adapters it reaches.
     *
     * @param performer qualified name of the performer
     * @param channels  names of the channels
     */
    public record SentChannels(String performer, List<String> channels) {

        /**
         * Validates the components and copies the list.
         *
         * @param performer not blank
         * @param channels  {@code null} becomes empty
         */
        public SentChannels {
            if (performer == null || performer.isBlank()) {
                throw new IllegalArgumentException("sent channels need a performer");
            }
            channels = channels == null ? List.of() : List.copyOf(channels);
        }
    }

    /**
     * A process a call activity starts, held by another application of the workspace.
     *
     * @param process     identifier of the process in the model
     * @param application the application holding it; {@code null} for the own application
     * @param key         the key of the process in that application
     */
    public record CalledProcess(String process, String application, String key) {

        /**
         * Validates the components.
         *
         * @param process     not blank
         * @param application application or {@code null}
         * @param key         not blank
         */
        public CalledProcess {
            if (process == null || process.isBlank() || key == null || key.isBlank()) {
                throw new IllegalArgumentException("a called process needs identifier and key");
            }
        }
    }

    /**
     * The binding of an element of a process to a performer of the code.
     *
     * @param process     key of the process
     * @param element     identifier of the element
     * @param origin      what binds them
     * @param application application of the performer
     * @param performer   the performer
     */
    public record StepBinding(String process, String element, Origin origin, String application,
            Performer performer) {

        /**
         * Validates the components.
         *
         * @param process     process; not blank
         * @param element     element; not blank
         * @param origin      origin; not {@code null}
         * @param application application; {@code null} becomes empty
         * @param performer   performer; not {@code null}
         */
        public StepBinding {
            if (process == null || element == null || origin == null || performer == null) {
                throw new IllegalArgumentException("a binding needs process, element, origin and performer");
            }
            application = application == null ? "" : application;
        }

        /**
         * Returns how the code names the work type of the binding.
         *
         * @return the kind of the type information
         */
        public TypeSource typeSource() {
            return performer.workType().source();
        }

        /**
         * What binds an element to a performer.
         */
        public enum Origin {

            /** The work type of the step. */
            WORK_TYPE,

            /** The work type of a companion of the step. */
            COMPANION,

            /** The identifier of the element, named in the code. */
            ELEMENT_ID;

            /**
             * Name for exports, e.g. {@code work-type}.
             *
             * @return the name in kebab case
             */
            public String label() {
                return name().toLowerCase(Locale.ROOT).replace('_', '-');
            }
        }
    }

    /**
     * Creates a performer of the work of a step, for tests and simple callers.
     *
     * @param type     class
     * @param method   method
     * @param workType work type
     * @param source   how the code names it
     * @return the performer
     */
    public static Performer performer(final de.kimmlingen.dddlens.domain.model.TypeRef type, final String method,
            final String workType, final TypeSource source) {
        return new Performer(type, method, new NamedValue(workType, source), Performer.Kind.STEP);
    }
}
