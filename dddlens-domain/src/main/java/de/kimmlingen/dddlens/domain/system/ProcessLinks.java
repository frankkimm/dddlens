package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.documentation.DeploymentSections;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.PerformerReach;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.StepBinding;
import de.kimmlingen.dddlens.domain.process.ProcessMessages;
import de.kimmlingen.dddlens.domain.process.StepCall;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Builds the process map of a system from the processes of its applications: who performs the steps of a process,
 * which applications the code of the performers reaches further, over interfaces or over channels other applications
 * receive from, which processes its call activities start and which processes its messages reach.
 */
public final class ProcessLinks {

    private ProcessLinks() {
    }

    /** Tells which participants receive what an application sends on some of its channels. */
    @FunctionalInterface
    public interface ChannelReceivers {

        /** Without channels between the applications. */
        ChannelReceivers NONE = (application, sent) -> Set.of();

        /**
         * Returns the receivers.
         *
         * @param application the sending application
         * @param sent        the channels it sends on, each with the sending class
         * @return the other participants receiving from these channels
         */
        Set<String> of(String application, List<MessageChannel> sent);
    }

    /**
     * Builds the map.
     *
     * @param models    the models of the analysed applications by name; applications without processes add none
     * @param relations the connections over interfaces between the participants of the system
     * @return the processes, sorted by application and key; empty if no application has processes
     */
    public static List<ProcessLink> of(final Map<String, ArchitectureModel> models,
            final Collection<InterfaceRelation> relations) {
        return of(models, relations, ChannelReceivers.NONE);
    }

    /**
     * Builds the map; a performer also reaches the participants receiving from the channels its code sends on.
     *
     * @param models    the models of the analysed applications by name; applications without processes add none
     * @param relations the connections over interfaces between the participants of the system
     * @param receivers who receives from the channels of an application
     * @return the processes, sorted by application and key; empty if no application has processes
     */
    public static List<ProcessLink> of(final Map<String, ArchitectureModel> models,
            final Collection<InterfaceRelation> relations, final ChannelReceivers receivers) {
        final ChannelReceivers channels = receivers == null ? ChannelReceivers.NONE : receivers;
        final Map<String, ProcessFacts> facts = new LinkedHashMap<>();
        models.forEach((name, model) -> {
            if (model != null && !model.processes().empty()) {
                facts.put(name, model.processes());
            }
        });
        final List<ProcessLink> links = new ArrayList<>();
        facts.forEach((application, processes) -> processes.entries().forEach(entry -> links.add(link(application,
            entry, processes, facts, models, relations == null ? List.of() : relations, channels))));
        return links.stream().sorted().toList();
    }

    private static ProcessLink link(final String application, final ProcessEntry entry, final ProcessFacts processes,
            final Map<String, ProcessFacts> facts, final Map<String, ArchitectureModel> models,
            final Collection<InterfaceRelation> relations, final ChannelReceivers receivers) {
        final List<StepBinding> bindings = processes.bindings().stream().filter(binding -> binding.process()
            .equals(entry.key())).toList();
        final Set<String> performers = new LinkedHashSet<>();
        final Set<String> reached = new LinkedHashSet<>();
        final List<StepCall> stepCalls = new ArrayList<>();
        for (final StepBinding binding : bindings) {
            final String performer = binding.application().isEmpty() ? application : binding.application();
            performers.add(performer);
            reached.addAll(reached(performer, binding.performer().type(), models.get(performer), relations,
                receivers));
            stepCalls.addAll(stepCalls(entry.key(), binding.element(), performer, binding.performer().type(),
                models, relations, receivers));
        }
        reached.removeAll(performers);
        final List<ProcessLink.Call> calls = new ArrayList<>();
        for (final ProcessElement element : entry.process().elements()) {
            if (element.kind() == ElementKind.CALL_ACTIVITY && element.calledProcess() != null
                && !element.calledProcess().startsWith("=")) {
                final Optional<Map.Entry<String, ProcessEntry>> called = holder(element.calledProcess(), application,
                    facts);
                calls.add(new ProcessLink.Call(element.id(), element.calledProcess(), called.map(Map.Entry::getKey)
                    .orElse(null), called.map(found -> found.getValue().key()).orElse(null)));
            }
        }
        return new ProcessLink(application, entry.key(), entry.process().label(), entry.deployed(),
            new ArrayList<>(performers), new ArrayList<>(reached), calls, messages(application, entry, bindings,
                facts), null, stepCalls);
    }

    /** The application and process holding a process identifier; the own application wins. */
    private static Optional<Map.Entry<String, ProcessEntry>> holder(final String processId, final String own,
            final Map<String, ProcessFacts> facts) {
        final List<Map.Entry<String, ProcessEntry>> found = new ArrayList<>();
        facts.forEach((application, processes) -> processes.entries().stream().filter(entry -> entry.versions()
            .stream().anyMatch(version -> version.process().id().equals(processId))).forEach(entry -> found.add(
                Map.entry(application, entry))));
        return found.stream().filter(holder -> holder.getKey().equals(own)).findFirst()
            .or(() -> found.stream().findFirst());
    }

    /** The processes waiting for what the model throws or the code of its performers publishes. */
    private static List<ProcessLink.Message> messages(final String application, final ProcessEntry entry,
            final List<StepBinding> bindings, final Map<String, ProcessFacts> facts) {
        final Map<String, ProcessLink.Basis> sent = new LinkedHashMap<>();
        ProcessMessages.thrown(entry).forEach(message -> sent.put(message, ProcessLink.Basis.MODEL));
        for (final StepBinding binding : bindings) {
            final String performer = binding.application().isEmpty() ? application : binding.application();
            final ProcessFacts code = facts.get(performer);
            if (code == null) {
                continue;
            }
            code.code().uses().stream().filter(use -> use.kind() == ProcessCodeUse.Kind.PUBLISHES_MESSAGE
                && use.type().equals(binding.performer().type())).forEach(use -> sent.putIfAbsent(use.value(),
                    ProcessLink.Basis.CODE));
        }
        final List<ProcessLink.Message> messages = new ArrayList<>();
        sent.forEach((message, basis) -> facts.forEach((target, processes) -> processes.entries().stream()
            .filter(other -> !(target.equals(application) && other.key().equals(entry.key())))
            .filter(other -> ProcessMessages.awaited(other).contains(message))
            .forEach(other -> messages.add(new ProcessLink.Message(message, target, other.key(), basis)))));
        return messages;
    }

    /**
     * The applications the code of a performer reaches over interfaces: the types it depends on, directly or through
     * further types and the implementations of interfaces, that are clients of another participant, and the
     * participants receiving from the channels these types send on. An outbound adapter leads to the clients it uses,
     * also to those without a role of their own.
     */
    private static Set<String> reached(final String application, final TypeRef performer,
            final ArchitectureModel model, final Collection<InterfaceRelation> relations,
            final ChannelReceivers receivers) {
        if (model == null) {
            return Set.of();
        }
        final Set<TypeRef> seen = PerformerReach.types(model, performer);
        final Set<String> reached = new LinkedHashSet<>();
        relations.stream().filter(relation -> relation.from().participant().equals(application)
            && relation.from().type() != null && seen.contains(relation.from().type())
            && !relation.to().participant().equals(application)).forEach(relation -> reached.add(relation.to()
                .participant()));
        final List<MessageChannel> sent = PerformerReach.sent(model, seen);
        if (!sent.isEmpty()) {
            receivers.of(application, sent).stream().filter(receiver -> !receiver.equals(application))
                .forEach(reached::add);
        }
        return reached;
    }

    /**
     * The other participants one step reaches: for each interface the code of its performer calls through a client,
     * the participant offering it; for each channel the code sends on, the participants receiving from it.
     */
    private static List<StepCall> stepCalls(final String process, final String element, final String application,
            final TypeRef performer, final Map<String, ArchitectureModel> models,
            final Collection<InterfaceRelation> relations, final ChannelReceivers receivers) {
        final ArchitectureModel model = models.get(application);
        if (model == null) {
            return List.of();
        }
        final Set<TypeRef> seen = PerformerReach.types(model, performer);
        final List<StepCall> calls = new ArrayList<>();
        relations.stream().filter(relation -> relation.from().participant().equals(application)
            && relation.from().type() != null && seen.contains(relation.from().type())
            && !relation.to().participant().equals(application)).forEach(relation -> calls.add(new StepCall(process,
                element, relation.to().participant(), models.containsKey(relation.to().participant()),
                relation.to().type() == null ? null : relation.to().type().qualifiedName(), relation.from().type()
                    .qualifiedName(), false, application)));
        for (final MessageChannel channel : PerformerReach.sent(model, seen)) {
            receivers.of(application, List.of(channel)).stream().filter(receiver -> !receiver.equals(application))
                .forEach(receiver -> calls.add(new StepCall(process, element, receiver, models.containsKey(receiver),
                    channel.name(), null, true, application)));
        }
        return calls;
    }

    /**
     * Returns the deliveries of an application, one per delivery into an environment.
     *
     * @param model       the deliveries of the workspace; {@code null} for none
     * @param application the name of the application
     * @return the deliveries, sorted by environment, then by definition
     */
    public static List<ProcessDelivery> deliveries(final DeploymentModel model, final String application) {
        if (model == null) {
            return List.of();
        }
        return model.deliveries().stream().filter(delivery -> delivery.delivers(application))
            .map(delivery -> new ProcessDelivery(delivery.environment(), delivery.definition(),
                ((delivery.chart() == null ? "" : delivery.chart().name()) + " " + (delivery.chart() == null ? ""
                    : delivery.chart().version())).strip(), delivery.release(), delivery.namespace(),
                DeploymentSections.treeLink(delivery.environment(), application)))
            .sorted(Comparator.comparing(ProcessDelivery::environment)
                .thenComparing(ProcessDelivery::definition))
            .toList();
    }
}
