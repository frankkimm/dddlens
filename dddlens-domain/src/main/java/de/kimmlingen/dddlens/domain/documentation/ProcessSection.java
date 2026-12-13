package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessConnections;
import de.kimmlingen.dddlens.domain.process.EventDefinition;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessVersion;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.StepBinding;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.process.Work;
import de.kimmlingen.dddlens.domain.source.SourceRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The section of the processes on the architecture page: per process its versions and, per element, the work type and
 * the code performing it. Every element has an anchor of its own and links to its line in the model file; every
 * performer links to its class.
 */
public final class ProcessSection {

    /** Prefix of the identifiers of the drawings of processes among the diagrams of a page. */
    public static final String DIAGRAM_PREFIX = "process:";

    private ProcessSection() {
    }

    /**
     * Builds the subsections, one per process.
     *
     * @param id      the section
     * @param facts   the processes of the application
     * @param anchors takes an anchor and tells whether it is still free
     * @return the subsections; empty without processes
     */
    static Optional<List<Section>> build(final SectionId id, final ProcessFacts facts,
            final Predicate<String> anchors) {
        return build(id, facts, anchors, performer -> List.of());
    }

    /**
     * Builds the subsections, one per process, with the use cases the performers of the steps lead to.
     *
     * @param id       the section
     * @param facts    the processes of the application
     * @param anchors  takes an anchor and tells whether it is still free
     * @param useCases the use cases a performer is or calls, by its qualified name, as name and link target
     *                 ({@code null} for none)
     * @return the subsections; empty without processes
     */
    static Optional<List<Section>> build(final SectionId id, final ProcessFacts facts,
            final Predicate<String> anchors, final Function<String, List<UseCaseLink>> useCases) {
        if (facts == null || facts.entries().isEmpty()) {
            return Optional.empty();
        }
        final List<Section> result = new ArrayList<>();
        for (final ProcessEntry entry : facts.entries()) {
            final String anchor = unique(anchor(entry.key(), null), anchors);
            Section.sub(anchor, Text.of(TextKey.SUB_PROCESS, entry.process().label(), entry.key()),
                blocks(facts, entry, anchors, useCases), List.of()).ifPresent(result::add);
        }
        return Optional.of(result);
    }

    /**
     * The anchor of a process or of one of its elements, the same on every page and in the web app.
     *
     * @param key     key of the process
     * @param element identifier of the element, or {@code null} for the process
     * @return the anchor, e.g. {@code process-order-task-check}
     */
    public static String anchor(final String key, final String element) {
        return Section.anchorOf("process", element == null ? key : key + "-" + element);
    }

    /**
     * The identifier of the drawing of a process among the diagrams of a page, for {@code diagram:} links.
     *
     * @param key key of the process
     * @return the identifier, e.g. {@code process:order}
     */
    public static String diagramId(final String key) {
        return DIAGRAM_PREFIX + key;
    }

    private static List<Block> blocks(final ProcessFacts facts, final ProcessEntry entry,
            final Predicate<String> anchors, final Function<String, List<UseCaseLink>> useCases) {
        final List<Block> blocks = new ArrayList<>();
        final List<Cell> versions = new ArrayList<>();
        for (final ProcessVersion version : entry.versions()) {
            final boolean leading = version == entry.leading();
            final TextKey key = version.deployed()
                ? leading ? TextKey.PROCESS_LEADING_DEPLOYED : TextKey.PROCESS_VERSION_DEPLOYED
                : leading ? TextKey.PROCESS_LEADING : TextKey.PROCESS_VERSION;
            versions.add(file(Cell.of(key, version.label()), version.model(), 0));
        }
        blocks.add(new Block.BulletList(versions));
        if (!entry.deployedBy().isEmpty()) {
            blocks.add(new Block.Paragraph(Text.of(TextKey.PROCESS_DEPLOYED_BY, String.join(", ",
                entry.deployedBy()))));
        }
        entry.differences().forEach(difference -> blocks.add(new Block.Notice(Text.of(TextKey.PROCESS_DIFFERENCE,
            difference))));
        final ProcessModel model = entry.leading().model();
        delivered(facts, entry, blocks);
        if (model.hasLayout()) {
            blocks.add(new Block.DiagramRef(diagramId(entry.key()), Text.of(TextKey.CAPTION_PROCESS,
                entry.process().label())));
        }
        final String own = model.origin().application();
        final List<List<Cell>> rows = new ArrayList<>();
        for (final ProcessElement element : entry.process().elements()) {
            if (element.kind() == ElementKind.ANNOTATION) {
                continue;
            }
            final String anchor = unique(anchor(entry.key(), element.id()), anchors);
            rows.add(List.of(file(Cell.code(element.label() + " (" + element.id() + ")"), model,
                model.line(element.id()).orElse(0)).anchored(anchor), Cell.of(element.kind().label()
                    + eventDefinition(element)), workType(element, facts.bindings(entry.key(), element.id())),
                performers(facts.bindings(entry.key(), element.id()), own), useCases(facts.bindings(entry.key(),
                    element.id()), own, useCases), called(code(Cell.of(details(element, model)),
                    facts.codeOf(model, element)), element, facts)));
        }
        Block.Table.of(List.of(Text.of(TextKey.COL_ELEMENT), Text.of(TextKey.COL_KIND), Text.of(
            TextKey.COL_WORK_TYPE), Text.of(TextKey.COL_PERFORMER), Text.of(TextKey.COL_USE_CASE),
            Text.of(TextKey.COL_DETAILS)), rows)
            .ifPresent(blocks::add);
        stepCalls(facts, entry, own, useCases, blocks);
        connections(ProcessConnections.of(facts, entry), blocks);
        return blocks;
    }

    /**
     * The other participants of the system the steps of a process call, one row per step and participant: the step
     * linked to its row, the participant to its page if it is an application of the workspace, the interface or
     * channel, the client and, where the use case the performer leads to has one, its sequence diagram.
     */
    private static void stepCalls(final ProcessFacts facts, final ProcessEntry entry, final String own,
            final Function<String, List<UseCaseLink>> useCases, final List<Block> blocks) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final ProcessElement element : entry.process().elements()) {
            final List<StepCall> calls = facts.stepCalls(entry.key(), element.id());
            if (calls.isEmpty()) {
                continue;
            }
            final List<UseCaseLink> reached = facts.bindings(entry.key(), element.id()).stream()
                .filter(binding -> binding.application().isEmpty() || binding.application().equals(own))
                .map(binding -> binding.performer().type().qualifiedName()).distinct()
                .flatMap(type -> useCases.apply(type).stream()).filter(link -> link.sequence() != null).distinct()
                .toList();
            final Cell sequence = reached.size() == 1 ? Cell.of(TextKey.LINK_SEQUENCE).linked(reached.getFirst()
                .sequence()) : Cell.of("");
            for (final StepCall call : calls) {
                final Cell participant = Cell.of(call.participant());
                rows.add(List.of(Cell.of(element.label()).linked("#" + anchor(entry.key(), element.id())),
                    call.application() ? participant.linked("page:" + call.participant()) : participant,
                    Cell.code(call.targetName()), client(call, own), sequence));
            }
        }
        Block.Table.of(List.of(Text.of(TextKey.COL_ELEMENT), Text.of(TextKey.COL_CALLS), Text.of(
            TextKey.COL_INTERFACE_OR_CHANNEL), Text.of(TextKey.COL_CLIENT), Text.of(TextKey.LINK_SEQUENCE)), rows)
            .ifPresent(table -> {
                blocks.add(new Block.Paragraph(Text.of(TextKey.PROCESS_STEP_CALLS)));
                blocks.add(table);
            });
    }

    /** The client of a call, linked to its source if the own application holds it. */
    private static Cell client(final StepCall call, final String own) {
        if (call.client().isEmpty()) {
            return Cell.of("");
        }
        final Cell cell = Cell.code(simple(call.client()));
        return call.caller().equals(own) ? cell.linked(SourceRef.type(call.client(), 0).link()) : cell;
    }

    /** Tables of the messages, errors and variables, each only if the process has some. */
    private static void connections(final ProcessConnections connections, final List<Block> blocks) {
        Block.Table.of(List.of(Text.of(TextKey.COL_MESSAGE), Text.of(TextKey.COL_ELEMENT), Text.of(
            TextKey.COL_SENDERS), Text.of(TextKey.COL_CHANNEL)), connections.messages().stream().map(message ->
                List.of(Cell.code(message.name()), Cell.code(String.join(", ", message.elements())), code(message
                    .senders()), Cell.code(message.link() == null ? "" : message.link().channel() != null
                        ? message.link().channel() : message.link().contract()))).toList())
            .ifPresent(blocks::add);
        Block.Table.of(List.of(Text.of(TextKey.COL_ERROR), Text.of(TextKey.COL_ELEMENT), Text.of(
            TextKey.COL_THROWERS)), connections.errors().stream().map(error -> List.of(Cell.code(error.code()),
                Cell.code(String.join(", ", error.elements())), code(error.throwers()))).toList())
            .ifPresent(blocks::add);
        Block.Table.of(List.of(Text.of(TextKey.COL_VARIABLE), Text.of(TextKey.COL_READERS), Text.of(
            TextKey.COL_WRITERS)), connections.variables().stream().map(variable -> List.of(Cell.code(
                variable.name()), Cell.code(String.join(", ", variable.readers())), Cell.code(String.join(", ",
                    variable.writers())))).toList())
            .ifPresent(blocks::add);
    }

    /** Code as {@code Type#method}, linked to the class when there is one. */
    private static Cell code(final List<String> code) {
        final Cell cell = Cell.code(String.join(", ", code.stream().map(name -> name.contains("#")
            ? simple(name.substring(0, name.indexOf('#'))) + name.substring(name.indexOf('#')) : simple(name))
            .toList()));
        final List<String> types = code.stream().map(name -> name.contains("#") ? name.substring(0,
            name.indexOf('#')) : name).distinct().toList();
        return types.size() == 1 ? cell.linked(SourceRef.type(types.getFirst(), 0).link()) : cell;
    }

    private static String simple(final String type) {
        return type.substring(type.lastIndexOf('.') + 1);
    }

    /** Links a cell to a line of the model file, if the file is known. */
    private static Cell file(final Cell cell, final ProcessModel model, final int line) {
        return model.file() == null ? cell : cell.linked(SourceRef.file(model.file().toString(), line).link());
    }

    private static String eventDefinition(final ProcessElement element) {
        return element.kind().event() && element.eventDefinition() != null
            && element.eventDefinition() != EventDefinition.NONE
            ? " (" + element.eventDefinition().name().toLowerCase(Locale.ROOT) + ")" : "";
    }

    private static String work(final Work work) {
        final List<String> parts = new ArrayList<>();
        if (work.workType() != null) {
            parts.add(work.workType());
        }
        work.companions().forEach(companion -> parts.add((companion.eventType() == null ? ""
            : companion.eventType() + ": ") + companion.workType()));
        return String.join(", ", parts);
    }

    /**
     * A use case a performer leads to.
     *
     * @param name   its name
     * @param target   where it is shown on the page, e.g. {@code #use-case-check-invoice}; {@code null} for nowhere
     * @param sequence link to its sequence diagram; {@code null} without one
     */
    record UseCaseLink(String name, String target, String sequence) {

        /**
         * Creates a link without sequence diagram.
         *
         * @param name   its name
         * @param target where it is shown on the page
         */
        UseCaseLink(final String name, final String target) {
            this(name, target, null);
        }
    }

    /** The use cases the performers of a step of the own application lead to; one links to its picture. */
    private static Cell useCases(final List<StepBinding> bindings, final String own,
            final Function<String, List<UseCaseLink>> useCases) {
        final List<UseCaseLink> links = bindings.stream().filter(binding -> binding.application().isEmpty()
            || binding.application().equals(own)).map(binding -> binding.performer().type().qualifiedName())
            .distinct().flatMap(type -> useCases.apply(type).stream()).distinct().toList();
        final Cell cell = Cell.code(String.join(", ", links.stream().map(UseCaseLink::name).toList()));
        return links.size() == 1 && links.getFirst().target() != null ? cell.linked(links.getFirst().target()) : cell;
    }

    /** The work type of a step; it links to the class declaring the constant the code names it with, if one. */
    private static Cell workType(final ProcessElement element, final List<StepBinding> bindings) {
        final Cell cell = Cell.code(work(element.work()));
        final List<String> owners = bindings.stream().map(binding -> binding.performer().workType().constantOwner())
            .flatMap(Optional::stream).distinct().toList();
        return owners.size() == 1 ? cell.linked(SourceRef.type(owners.getFirst(), 0).link()) : cell;
    }

    /** The performers of a step; one links to its method, several are named together. */
    private static Cell performers(final List<StepBinding> bindings, final String own) {
        final List<String> names = bindings.stream().map(binding -> binding.performer().type().qualifiedName()
            + (binding.performer().method() == null || binding.performer().method().isBlank() ? ""
                : "#" + binding.performer().method()) + (binding.application().isEmpty()
                    || binding.application().equals(own) ? "" : " (" + binding.application() + ")")).distinct()
            .toList();
        final Cell cell = Cell.code(String.join(", ", names));
        final List<StepBinding> local = bindings.stream().filter(binding -> binding.application().isEmpty()
            || binding.application().equals(own)).toList();
        final List<String> types = local.stream().map(binding -> binding.performer().type().qualifiedName())
            .distinct().toList();
        if (types.size() != 1) {
            return cell;
        }
        // one method links to its line, several methods of the class to the class
        final List<Integer> lines = local.stream().map(binding -> binding.performer().line()).distinct().toList();
        return cell.linked(SourceRef.type(types.getFirst(), lines.size() == 1 ? lines.getFirst() : 0).link());
    }

    /**
     * The environments and deliveries of the application of a deployed process, each environment linked to the tree
     * of resources of the application there.
     */
    private static void delivered(final ProcessFacts facts, final ProcessEntry entry, final List<Block> blocks) {
        if (facts.deliveries().isEmpty() || !entry.deployed()) {
            return;
        }
        final List<List<Cell>> rows = facts.deliveries().stream().map(delivery -> List.of(tree(delivery),
            Cell.of(delivery.definition()), Cell.of(delivery.chart()), Cell.code(delivery.release()),
            Cell.code(delivery.namespace()))).toList();
        Block.Table.of(List.of(Text.of(TextKey.COL_ENVIRONMENT), Text.of(TextKey.COL_DELIVERY),
            Text.of(TextKey.COL_CHART), Text.of(TextKey.COL_RELEASE), Text.of(TextKey.COL_NAMESPACE)), rows)
            .ifPresent(table -> {
                blocks.add(new Block.Paragraph(Text.of(TextKey.PROCESS_DELIVERED)));
                blocks.add(table);
            });
    }

    /** The environment of a delivery, linked to the tree of resources there if the delivery names it. */
    private static Cell tree(final ProcessDelivery delivery) {
        final Cell cell = Cell.of(delivery.environment());
        return delivery.tree().isBlank() ? cell : cell.linked(delivery.tree());
    }

    /**
     * Links the details of a call activity to the process it starts: on this page, or on the page of the other
     * application of the workspace holding it.
     */
    private static Cell called(final Cell cell, final ProcessElement element, final ProcessFacts facts) {
        if (element.kind() != ElementKind.CALL_ACTIVITY || element.calledProcess() == null) {
            return cell;
        }
        return facts.holder(element.calledProcess()).map(holder -> cell.linked((holder.application() == null ? ""
            : "page:" + holder.application()) + "#" + anchor(holder.key(), null))).orElse(cell);
    }

    /** Links the details of an element to the one class sending, receiving or throwing what it names, if one. */
    private static Cell code(final Cell cell, final List<ProcessCodeUse> uses) {
        final List<String> types = uses.stream().map(use -> use.type().qualifiedName()).distinct().toList();
        return types.size() == 1 ? cell.linked(SourceRef.type(types.getFirst(), 0).link()) : cell;
    }

    private static String details(final ProcessElement element, final ProcessModel model) {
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
        return String.join(", ", parts);
    }

    private static String unique(final String anchor, final Predicate<String> anchors) {
        String candidate = anchor;
        int index = 2;
        while (!anchors.test(candidate)) {
            candidate = anchor + "-" + index++;
        }
        return candidate;
    }
}
