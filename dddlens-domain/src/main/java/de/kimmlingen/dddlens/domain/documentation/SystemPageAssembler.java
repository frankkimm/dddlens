package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.system.ChannelRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Builds the overview page of a system: context map and components, external systems, relations, the applications
 * with links to their pages, the interfaces without a known consumer and the findings of the system overview.
 */
public final class SystemPageAssembler {

    /**
     * Builds the page.
     *
     * @param input the system and its applications
     * @return the page
     */
    public Page assemble(final SystemPageInput input) {
        Objects.requireNonNull(input, "input");
        final List<Section> sections = new ArrayList<>();
        if (input.sections().contains(SectionId.CONTEXT)) {
            context(input).ifPresent(sections::add);
        }
        if (input.sections().contains(SectionId.SYSTEMS)) {
            systems(input).ifPresent(sections::add);
        }
        if (input.sections().contains(SectionId.RELATIONS)) {
            relations(input).ifPresent(sections::add);
        }
        if (input.sections().contains(SectionId.APPLICATIONS)) {
            applications(input).ifPresent(sections::add);
        }
        if (input.sections().contains(SectionId.UNUSED_INTERFACES)) {
            unused(input).ifPresent(sections::add);
        }
        if (input.sections().contains(SectionId.SYSTEM_FINDINGS)) {
            findings(input).ifPresent(sections::add);
        }
        return new Page(input.id(), Text.of(TextKey.PAGE_SYSTEM, input.header().subject()), input.header(),
            sections);
    }

    private static Optional<Section> context(final SystemPageInput input) {
        final List<Block> blocks = new ArrayList<>();
        if (input.contextMap() != null) {
            blocks.add(new Block.DiagramRef(input.contextMap(), Text.of(TextKey.CAPTION_CONTEXT_MAP)));
        }
        if (input.components() != null) {
            blocks.add(new Block.DiagramRef(input.components(), Text.of(TextKey.CAPTION_COMPONENTS)));
        }
        input.contractChannels().forEach((contractChannel, diagram) -> blocks.add(new Block.DiagramRef(diagram,
            Text.of(TextKey.CAPTION_CONTRACT_CHANNEL, contractChannel.substring(contractChannel.indexOf('#') + 1)))));
        return Section.of(SectionId.CONTEXT, blocks, List.of());
    }

    /** A contract channel by its title, else its name, linked to its diagram when one was drawn. */
    private static Cell contractChannel(final SystemPageInput input, final String contractChannel) {
        if (contractChannel == null) {
            return Cell.of("");
        }
        final int hash = contractChannel.indexOf('#');
        final String name = contractChannel.substring(hash + 1);
        final String shown = hash < 0 ? name : input.system().contracts()
            .channel(contractChannel.substring(0, hash), name).map(channel -> channel.title() == null
                || channel.title().isBlank() ? name : channel.title()).orElse(name);
        final String diagram = input.contractChannels().get(contractChannel);
        return diagram == null ? Cell.of(shown) : Cell.of(shown).linked("diagram:" + diagram);
    }

    private static Optional<Section> systems(final SystemPageInput input) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final SystemParticipant participant : input.system().participants()) {
            if (participant instanceof SystemParticipant.ExternalParticipant external) {
                final ExternalSystem system = external.system();
                rows.add(List.of(Cell.of(system.name()), Cell.of(system.kind() == null ? null
                    : system.kind().fileName()), Cell.of(system.description()), system.status() == SystemStatus.PLANNED
                        ? Cell.of(TextKey.STATE_PLANNED) : Cell.of(TextKey.STATE_EXISTING)));
            }
        }
        sort(rows);
        return Block.Table.of(List.of(Text.of(TextKey.COL_SYSTEM), Text.of(TextKey.COL_KIND),
            Text.of(TextKey.COL_DESCRIPTION), Text.of(TextKey.COL_STATE)), rows)
            .flatMap(table -> Section.of(SectionId.SYSTEMS, List.of(table), List.of()));
    }

    private static Optional<Section> relations(final SystemPageInput input) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final InterfaceRelation relation : input.system().interfaceRelations()) {
            rows.add(List.of(Cell.of(relation.from().participant()), Cell.of(relation.to().participant()),
                Cell.code(relation.to().type() == null ? null : relation.to().type().simpleName()),
                Cell.code(relation.from().type() == null ? null : relation.from().type().simpleName()),
                Cell.of(kind(input, relation.from().participant(), relation.to().participant())),
                relation.source() instanceof InterfaceRelation.Declared
                    ? Cell.of(TextKey.ORIGIN_DECLARED) : Cell.of(TextKey.ORIGIN_DERIVED)));
        }
        for (final ChannelRelation relation : input.system().channelRelations()) {
            // the queue of the receiver follows the channel; the contract channel stands where a client would
            rows.add(List.of(Cell.of(relation.from()), Cell.of(relation.to()), Cell.code(relation.channel()
                + (relation.subscription() == null ? "" : " (" + relation.subscription() + ")")),
                contractChannel(input, relation.contractChannel()),
                Cell.of(relation.technology().label()), Cell.of(switch (relation.basis()) {
                    case CODE_NAME -> TextKey.ORIGIN_DERIVED;
                    case CONFIGURATION -> TextKey.ORIGIN_CONFIGURATION;
                    case CONTRACT -> TextKey.ORIGIN_CONTRACT;
                    case WORKSPACE -> TextKey.ORIGIN_WORKSPACE;
                })));
        }
        sort(rows);
        return Block.Table.of(List.of(Text.of(TextKey.COL_FROM), Text.of(TextKey.COL_TO),
            Text.of(TextKey.COL_INTERFACE), Text.of(TextKey.COL_CLIENT), Text.of(TextKey.COL_KIND),
            Text.of(TextKey.COL_ORIGIN)), rows)
            .flatMap(table -> Section.of(SectionId.RELATIONS, List.of(table), List.of()));
    }

    /** The kind of the relationship between two systems, e.g. {@code conformist}; {@code null} if none is known. */
    private static String kind(final SystemPageInput input, final String downstream, final String upstream) {
        return input.system().contextRelations().stream()
            .filter(relation -> relation.downstream().equals(downstream) && relation.upstream().equals(upstream))
            .map(relation -> relation.kind() == null ? null : relation.kind().fileName())
            .filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static Optional<Section> applications(final SystemPageInput input) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final SystemPageInput.ApplicationEntry application : input.applications()) {
            final Cell name = Cell.of(application.name());
            rows.add(List.of(application.page() == null ? name : name.linked("page:" + application.page()),
                Cell.of(application.version()), application.failure() == null ? Cell.of(TextKey.STATE_DOCUMENTED)
                    : Cell.of(TextKey.STATE_FAILED, application.failure())));
        }
        sort(rows);
        return Block.Table.of(List.of(Text.of(TextKey.COL_APPLICATION), Text.of(TextKey.COL_VERSION),
            Text.of(TextKey.COL_STATE)), rows)
            .flatMap(table -> Section.of(SectionId.APPLICATIONS, List.of(table), List.of()));
    }

    private static Optional<Section> unused(final SystemPageInput input) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final UnusedInterface unused : input.unused()) {
            rows.add(List.of(Cell.of(unused.application()), Cell.code(unused.name()),
                unused.certainty() == UnusedInterface.Certainty.CONSUMER_UNDETERMINED
                    ? Cell.of(TextKey.CONSUMER_UNDETERMINED) : Cell.of("")));
        }
        sort(rows);
        return Block.Table.of(List.of(Text.of(TextKey.COL_APPLICATION), Text.of(TextKey.COL_INTERFACE),
            Text.of(TextKey.COL_STATE)), rows)
            .flatMap(table -> Section.of(SectionId.UNUSED_INTERFACES, List.of(table), List.of()));
    }

    private static Optional<Section> findings(final SystemPageInput input) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final SystemFinding finding : input.system().findings().stream().sorted().toList()) {
            rows.add(List.of(Cell.of(finding.severity() == Severity.ERROR ? TextKey.SEVERITY_ERROR
                    : finding.severity() == Severity.WARNING ? TextKey.SEVERITY_WARNING : TextKey.SEVERITY_INFO),
                Cell.code(finding.category().name().toLowerCase(Locale.ROOT).replace('_', '-')),
                Cell.of(finding.participant()), Cell.of(finding.message())));
        }
        return Block.Table.of(List.of(Text.of(TextKey.COL_SEVERITY), Text.of(TextKey.COL_CODE),
            Text.of(TextKey.COL_APPLICATION), Text.of(TextKey.COL_MESSAGE)), rows)
            .flatMap(table -> Section.of(SectionId.SYSTEM_FINDINGS, List.of(table), List.of()));
    }

    private static void sort(final List<List<Cell>> rows) {
        rows.sort(Comparator.comparing((List<Cell> row) -> key(row.get(0))).thenComparing(row -> key(row.get(1))));
    }

    private static String key(final Cell cell) {
        return cell.text().literal() != null ? cell.text().literal() : cell.text().key().name();
    }
}
