package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.OpenPerformer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessVersion;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.StepBinding;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessError;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessFlow;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessMessage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Binds the steps of the processes of an application to the performers of all applications it knows, by work type
 * and by the identifiers of elements the code names, and raises the findings between models and code: steps without
 * code, performers without step, open work types, missing called processes, messages without sender, unused and
 * unknown errors, unknown elements and variables nobody sets.
 */
public final class ProcessBinding {

    /** The kinds of findings the binding raises; binding again across a workspace replaces them. */
    public static final Set<FindingCategory> CATEGORIES = Set.of(FindingCategory.PROCESS_STEP_WITHOUT_CODE,
        FindingCategory.PERFORMER_WITHOUT_STEP, FindingCategory.PROCESS_WORK_TYPE_OPEN,
        FindingCategory.CALLED_PROCESS_MISSING, FindingCategory.MESSAGE_WITHOUT_SENDER,
        FindingCategory.PROCESS_ERROR_UNUSED, FindingCategory.PROCESS_ERROR_UNKNOWN,
        FindingCategory.PROCESS_ELEMENT_ID_UNKNOWN, FindingCategory.PROCESS_VARIABLE_UNSET);

    private ProcessBinding() {
    }

    /**
     * Binds the processes of one application.
     *
     * @param application the application whose processes are bound
     * @param all         the processes and code of all applications known, including this one
     * @param findings    collects the findings of this application
     * @return the bindings of the steps of this application
     */
    public static List<StepBinding> bind(final Applied application, final List<Applied> all,
            final List<Finding> findings) {
        final List<StepBinding> bindings = new ArrayList<>();
        final Map<String, List<Located>> performersByType = new LinkedHashMap<>();
        for (final Applied other : all) {
            for (final Performer performer : other.code().performers()) {
                performersByType.computeIfAbsent(performer.workType().value(), type -> new ArrayList<>())
                    .add(new Located(other.name(), performer));
            }
        }
        final Set<String> knownProcesses = new LinkedHashSet<>();
        all.forEach(other -> other.entries().forEach(entry -> entry.versions()
            .forEach(version -> knownProcesses.add(version.process().id()))));
        for (final ProcessEntry entry : application.entries()) {
            final Process process = entry.process();
            for (final ProcessElement element : process.elements()) {
                bindWork(entry, element, performersByType, bindings, findings);
                if (element.kind() == ElementKind.CALL_ACTIVITY && element.calledProcess() != null
                    && !element.calledProcess().startsWith("=") && !knownProcesses.contains(element.calledProcess())) {
                    findings.add(Finding.of(FindingCategory.CALLED_PROCESS_MISSING, null, process.label(),
                        element.label(), element.calledProcess()));
                }
            }
        }
        bindElementIds(application, bindings, findings);
        performersWithoutStep(application, all, findings);
        for (final OpenPerformer open : application.code().openPerformers()) {
            findings.add(Finding.of(FindingCategory.PROCESS_WORK_TYPE_OPEN, open.type(), open.type().simpleName()
                + (open.method().isEmpty() ? "" : "." + open.method()), open.file().isEmpty() ? "a registration"
                : open.file() + ":" + open.line(), open.reason()));
        }
        messages(application, all, findings);
        errors(application, all, findings);
        variables(application, findings);
        return List.copyOf(bindings);
    }

    private static void bindWork(final ProcessEntry entry, final ProcessElement element,
            final Map<String, List<Located>> performersByType, final List<StepBinding> bindings,
            final List<Finding> findings) {
        final Work work = element.work();
        final Process process = entry.process();
        if (work.workType() != null) {
            if (work.dynamic()) {
                findings.add(Finding.of(FindingCategory.PROCESS_WORK_TYPE_OPEN, null, process.label(),
                    element.label(), work.workType()));
            } else {
                final List<Located> found = performersByType.getOrDefault(work.workType(), List.of()).stream()
                    .filter(located -> located.performer().kind() != Performer.Kind.COMPANION).toList();
                final List<Located> any = found.isEmpty() ? performersByType.getOrDefault(work.workType(), List.of())
                    : found;
                any.forEach(located -> bindings.add(new StepBinding(entry.key(), element.id(),
                    StepBinding.Origin.WORK_TYPE, located.application(), located.performer())));
                if (any.isEmpty() && entry.deployed()) {
                    findings.add(Finding.of(FindingCategory.PROCESS_STEP_WITHOUT_CODE, null, process.label(),
                        element.label(), work.workType()));
                }
            }
        }
        for (final Work.Companion companion : work.companions()) {
            if (companion.dynamic()) {
                continue;
            }
            final List<Located> found = performersByType.getOrDefault(companion.workType(), List.of());
            found.forEach(located -> bindings.add(new StepBinding(entry.key(), element.id(),
                StepBinding.Origin.COMPANION, located.application(), located.performer())));
            if (found.isEmpty() && entry.deployed()) {
                findings.add(Finding.of(FindingCategory.PROCESS_STEP_WITHOUT_CODE, null, process.label(),
                    element.label(), companion.workType()));
            }
        }
    }

    /** Binds the elements the code names by identifier and reports those no deployed model has. */
    private static void bindElementIds(final Applied application, final List<StepBinding> bindings,
            final List<Finding> findings) {
        for (final ProcessCodeUse use : application.code().uses(ProcessCodeUse.Kind.USES_ELEMENT_ID)) {
            boolean bound = false;
            for (final ProcessEntry entry : application.entries()) {
                if (entry.process().element(use.value()).isPresent()) {
                    bindings.add(new StepBinding(entry.key(), use.value(), StepBinding.Origin.ELEMENT_ID,
                        application.name(), new Performer(use.type(), use.method(), new NamedValue(use.value(),
                            use.source()), Performer.Kind.STEP)));
                    bound = true;
                }
            }
            if (!bound) {
                findings.add(Finding.of(FindingCategory.PROCESS_ELEMENT_ID_UNKNOWN, use.type(),
                    use.type().simpleName() + (use.method().isEmpty() ? "" : "." + use.method()), use.value(),
                    elementHint(application, use.value())));
            }
        }
    }

    private static String elementHint(final Applied application, final String id) {
        for (final ProcessEntry entry : application.entries()) {
            for (final ProcessVersion version : entry.versions()) {
                for (final ProcessElement element : version.process().elements()) {
                    if (element.id().equals(id) && version != entry.leading()) {
                        return "; the version " + version.label() + " has it";
                    }
                    if (element.id().equalsIgnoreCase(id)) {
                        return "; " + element.id() + " in " + version.label() + " differs only in case";
                    }
                }
            }
        }
        return "";
    }

    /** Reports performers whose work type no deployed model of the known applications names. */
    private static void performersWithoutStep(final Applied application, final List<Applied> all,
            final List<Finding> findings) {
        final Set<String> named = new LinkedHashSet<>();
        final Map<String, String> otherVersions = new LinkedHashMap<>();
        for (final Applied other : all) {
            final boolean noDeployment = other.code().deployments().isEmpty();
            for (final ProcessEntry entry : other.entries()) {
                for (final ProcessVersion version : entry.versions()) {
                    // without any deployment in its code an application counts its own models as deployed
                    final boolean counts = version.deployed() || noDeployment && !version.model().origin().further();
                    for (final String type : version.process().workTypes()) {
                        if (counts) {
                            named.add(type);
                        } else {
                            otherVersions.putIfAbsent(type, version.label());
                        }
                    }
                }
            }
        }
        final Set<String> reported = new LinkedHashSet<>();
        for (final Performer performer : application.code().performers()) {
            final String type = performer.workType().value();
            if (named.contains(type) || !reported.add(performer.type().qualifiedName() + "#" + type)) {
                continue;
            }
            final String version = otherVersions.get(type);
            findings.add(Finding.of(FindingCategory.PERFORMER_WITHOUT_STEP, performer.type(),
                performer.type().simpleName() + (performer.method().isEmpty() ? "" : "." + performer.method()), type,
                version == null ? "" : "; the version " + version + " names it"));
        }
    }

    /** Reports messages a deployed process waits for that no code of the known applications sends. */
    private static void messages(final Applied application, final List<Applied> all, final List<Finding> findings) {
        final Set<String> sent = new LinkedHashSet<>();
        for (final Applied other : all) {
            other.code().uses().stream().filter(use -> use.kind() == ProcessCodeUse.Kind.PUBLISHES_MESSAGE
                || use.kind() == ProcessCodeUse.Kind.CORRELATES_MESSAGE).forEach(use -> sent.add(use.value()));
            // a process that throws a message sends it as well
            other.entries().forEach(entry -> entry.process().elements().stream()
                .filter(element -> element.kind() == ElementKind.INTERMEDIATE_THROW_EVENT
                    || element.kind() == ElementKind.END_EVENT || element.kind() == ElementKind.SEND_TASK)
                .forEach(element -> entry.leading().model().message(element.message())
                    .map(ProcessMessage::name).ifPresent(sent::add)));
        }
        for (final ProcessEntry entry : application.entries()) {
            if (!entry.deployed()) {
                continue;
            }
            final ProcessModel model = entry.leading().model();
            for (final ProcessElement element : entry.process().elements()) {
                if (!waits(element)) {
                    continue;
                }
                final Optional<ProcessMessage> message = model.message(element.message());
                if (message.isEmpty() || message.get().placeholder() || sent.contains(message.get().name())
                    || fromOutside(model, element)) {
                    continue;
                }
                findings.add(Finding.of(FindingCategory.MESSAGE_WITHOUT_SENDER, null, entry.process().label(),
                    message.get().name()));
            }
        }
    }

    static boolean waits(final ProcessElement element) {
        return element.eventDefinition() == EventDefinition.MESSAGE && (element.kind() == ElementKind.START_EVENT
            || element.kind() == ElementKind.INTERMEDIATE_CATCH_EVENT || element.kind() == ElementKind.BOUNDARY_EVENT)
            || element.kind() == ElementKind.RECEIVE_TASK;
    }

    /** Tells whether a message flow brings the message from a participant outside the model. */
    static boolean fromOutside(final ProcessModel model, final ProcessElement element) {
        return model.messageFlows().stream().anyMatch(flow -> flow.target().equals(element.id())
            && (model.external(flow.source()) || model.processes().stream().noneMatch(process ->
                process.element(flow.source()).isPresent())));
    }

    /** Reports declared errors nobody throws and thrown codes no model declares. */
    private static void errors(final Applied application, final List<Applied> all, final List<Finding> findings) {
        final Set<String> thrown = new LinkedHashSet<>();
        all.forEach(other -> other.code().uses(ProcessCodeUse.Kind.THROWS_ERROR).forEach(use -> thrown.add(
            use.value())));
        final Set<String> declared = new LinkedHashSet<>();
        for (final Applied other : all) {
            other.entries().forEach(entry -> entry.versions().forEach(version -> version.model().errors().stream()
                .map(ProcessError::code).filter(java.util.Objects::nonNull).forEach(declared::add)));
        }
        for (final ProcessEntry entry : application.entries()) {
            if (!entry.deployed()) {
                continue;
            }
            final ProcessModel model = entry.leading().model();
            final Set<String> caught = new LinkedHashSet<>();
            entry.process().elements().stream().filter(element -> element.error() != null)
                .forEach(element -> caught.add(element.error()));
            for (final ProcessError error : model.errors()) {
                if (error.code() != null && caught.contains(error.id()) && !thrown.contains(error.code())) {
                    findings.add(Finding.of(FindingCategory.PROCESS_ERROR_UNUSED, null, entry.process().label(),
                        error.code()));
                }
            }
        }
        final Set<String> reported = new LinkedHashSet<>();
        for (final ProcessCodeUse use : application.code().uses(ProcessCodeUse.Kind.THROWS_ERROR)) {
            if (!declared.contains(use.value()) && reported.add(use.value())) {
                findings.add(Finding.of(FindingCategory.PROCESS_ERROR_UNKNOWN, use.type(), use.type().simpleName(),
                    use.value()));
            }
        }
    }

    /** Reports variables a deployed process reads that neither its model nor the code sets. */
    private static void variables(final Applied application, final List<Finding> findings) {
        final Set<String> written = new LinkedHashSet<>();
        application.code().uses(ProcessCodeUse.Kind.WRITES_VARIABLE).forEach(use -> written.add(use.value()));
        for (final ProcessEntry entry : application.entries()) {
            if (!entry.deployed()) {
                continue;
            }
            final Set<String> setInModel = new LinkedHashSet<>(written);
            entry.process().elements().forEach(element -> setInModel.addAll(element.writes()));
            final Set<String> read = new LinkedHashSet<>();
            entry.process().elements().forEach(element -> read.addAll(element.reads()));
            entry.process().flows().stream().map(ProcessFlow::readVariables).forEach(read::addAll);
            final Set<String> lowerWritten = new LinkedHashSet<>();
            setInModel.forEach(name -> lowerWritten.add(name.toLowerCase(Locale.ROOT)));
            for (final String variable : read) {
                if (!lowerWritten.contains(variable.toLowerCase(Locale.ROOT))) {
                    findings.add(Finding.of(FindingCategory.PROCESS_VARIABLE_UNSET, null, entry.process().label(),
                        variable));
                }
            }
        }
    }

    /**
     * The processes and code of one application, as the binding sees them.
     *
     * @param name    name of the application
     * @param entries its processes with their versions
     * @param code    what its code does with processes
     */
    public record Applied(String name, List<ProcessEntry> entries, ProcessCode code) {

        /**
         * Normalises the components.
         *
         * @param name    name; {@code null} becomes empty
         * @param entries processes; {@code null} becomes empty
         * @param code    code; {@code null} becomes {@link ProcessCode#NONE}
         */
        public Applied {
            name = name == null ? "" : name;
            entries = entries == null ? List.of() : List.copyOf(entries);
            code = code == null ? ProcessCode.NONE : code;
        }
    }

    /** A performer with its application. */
    private record Located(String application, Performer performer) {
    }
}
