package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.Environment;
import de.kimmlingen.dddlens.domain.deployment.EnvironmentGroups;
import de.kimmlingen.dddlens.domain.deployment.EnvironmentMatrix;
import de.kimmlingen.dddlens.domain.deployment.MeshCheck;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.process.ProcessDelivery;
import de.kimmlingen.dddlens.domain.system.ChannelRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.ProcessEnvironments;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemMembership;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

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
        if (input.sections().contains(SectionId.PROCESS_MAP)) {
            processMap(input).ifPresent(sections::add);
        }
        if (input.sections().contains(SectionId.SYSTEM_DEPLOYMENT)) {
            deployment(input).ifPresent(sections::add);
        }
        if (input.sections().contains(SectionId.CATALOG)) {
            catalog(input).ifPresent(sections::add);
        }
        // the contracts stand with the system, before its findings
        if (input.sections().contains(SectionId.API_CONTRACTS)) {
            ApiContractSection.of(input.system()).ifPresent(sections::add);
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
        // the legend of the systems right below the diagrams whose outlines it explains
        if (!input.system().groups().isEmpty() && (input.contextMap() != null || input.components() != null)) {
            blocks.add(new Block.Group(Text.of(TextKey.COL_PRODUCT_SYSTEM), systemLegend(input.system())));
        }
        input.contractChannels().forEach((contractChannel, diagram) -> blocks.add(new Block.DiagramRef(diagram,
            Text.of(TextKey.CAPTION_CONTRACT_CHANNEL, contractChannel.substring(contractChannel.indexOf('#') + 1)))));
        return Section.of(SectionId.CONTEXT, blocks, List.of());
    }

    /**
     * The legend of the systems: color, title and origin of each system, a row for the boxes without system if there
     * are such boxes next to boxes with one, and the note that each box is a bounded context of its own.
     */
    private static List<Block> systemLegend(final SystemModel system) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final SystemMembership member : system.groups().systems()) {
            rows.add(List.of(Cell.color(member.color().hex()), Cell.of(member.title()), Cell.of(member.origin()
                == SystemMembership.Origin.CATALOG ? TextKey.ORIGIN_CATALOG : TextKey.ORIGIN_WORKSPACE)));
        }
        if (system.participants().stream().filter(participant -> !(participant instanceof SystemParticipant
            .ExternalParticipant external && external.system().kind() == ExternalSystem.Kind.DATABASE))
            .anyMatch(participant -> !member(system, participant))) {
            rows.add(List.of(Cell.of(""), Cell.of(TextKey.SYSTEM_NONE), Cell.of("")));
        }
        final List<Block> blocks = new ArrayList<>();
        Block.Table.of(List.of(Text.of(TextKey.COL_COLOR), Text.of(TextKey.COL_PRODUCT_SYSTEM),
            Text.of(TextKey.COL_ORIGIN)), rows).ifPresent(blocks::add);
        blocks.add(new Block.Paragraph(Text.of(TextKey.SYSTEM_LEGEND_NOTE)));
        return blocks;
    }

    /** Whether a participant belongs to a system; a frontend may be known as analysed frontend or as external one. */
    private static boolean member(final SystemModel system, final SystemParticipant participant) {
        return system.groups().ofBox(participant.name(),
            participant instanceof SystemParticipant.ExternalParticipant).isPresent();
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

    /** The environments a process is delivered to; one environment leads to the tree of resources there. */
    private static Cell environments(final ProcessLink link) {
        final List<String> environments = link.deliveries().stream().map(ProcessDelivery::environment).distinct()
            .toList();
        final Cell cell = Cell.of(String.join(", ", environments));
        return environments.size() == 1 ? cell.linked(DeploymentSections.treeLink(environments.getFirst(),
            link.application())) : cell;
    }

    /** The process map and per process the applications taking part, the processes it starts and messages to. */
    private static Optional<Section> processMap(final SystemPageInput input) {
        final List<Block> blocks = new ArrayList<>();
        if (input.processMap() != null && !input.system().processLinks().isEmpty()) {
            blocks.add(new Block.DiagramRef(input.processMap(), Text.of(TextKey.CAPTION_PROCESS_MAP)));
        }
        final Map<String, String> pages = new HashMap<>();
        input.applications().stream().filter(application -> application.page() != null)
            .forEach(application -> pages.put(application.name(), application.page()));
        final List<List<Cell>> rows = new ArrayList<>();
        for (final ProcessLink link : input.system().processLinks()) {
            final Cell application = Cell.of(link.application());
            rows.add(List.of(pages.containsKey(link.application()) ? application.linked("page:" + pages.get(
                link.application())) : application, Cell.of(link.name().equals(link.process()) ? link.name()
                    : link.name() + " (" + link.process() + ")"),
                Cell.of(String.join(", ", link.performers())), Cell.of(String.join(", ", link.reached())),
                Cell.of(String.join(", ", link.calls().stream().map(call -> call.known() ? call.application() + " / "
                    + call.key() : call.process()).toList())), Cell.of(String.join(", ", link.messages().stream()
                        .map(message -> message.message() + " → " + message.application() + " / " + message.process())
                        .toList())), environments(link)));
        }
        Block.Table.of(List.of(Text.of(TextKey.COL_APPLICATION), Text.of(TextKey.COL_PROCESS), Text.of(
            TextKey.COL_PERFORMED_BY), Text.of(TextKey.COL_REACHES), Text.of(TextKey.COL_STARTS), Text.of(
                TextKey.COL_MESSAGES), Text.of(TextKey.COL_ENVIRONMENT)), rows).ifPresent(blocks::add);
        return Section.of(SectionId.PROCESS_MAP, blocks, List.of());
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

    /**
     * The environment matrix: one row per application, one column per environment, each cell with chart, version
     * and images, linked to the tree of resources. From {@link EnvironmentGroups#THRESHOLD} environments on it is
     * turned, one row per environment, in groups.
     */
    private static Optional<Section> deployment(final SystemPageInput input) {
        final DeploymentModel model = input.system().deployment();
        final List<Environment> environments = model.environments();
        final EnvironmentMatrix matrix = EnvironmentMatrix.of(model, input.system().catalog());
        final EnvironmentGroups layout = EnvironmentGroups.of(model);
        final List<Block> blocks = new ArrayList<>();
        if (layout.rotated()) {
            final List<String> applications = matrix.rows().stream().map(EnvironmentMatrix.Row::application)
                .toList();
            final List<Text> columns = new ArrayList<>(List.of(Text.of(TextKey.COL_ENVIRONMENT)));
            applications.forEach(application -> columns.add(Text.literal(application)));
            blocks.addAll(grouped(layout, columns, environment -> {
                final List<Cell> row = new ArrayList<>(List.of(Cell.of(environment)));
                applications.forEach(application -> row.add(matrixCell(model, environment, application)));
                return row;
            }));
        } else {
            matrix(model, matrix, environments).ifPresent(blocks::add);
        }
        final List<Block> processes = processes(input, layout);
        if (!processes.isEmpty()) {
            blocks.add(new Block.Paragraph(Text.of(TextKey.PROCESS_ENVIRONMENTS_INTRO)));
            blocks.addAll(processes);
        }
        mesh(model).ifPresent(table -> {
            blocks.add(new Block.Paragraph(Text.of(TextKey.MESH_INTRO)));
            blocks.add(table);
        });
        return Section.of(SectionId.SYSTEM_DEPLOYMENT, blocks, List.of());
    }

    /** The matrix with one column per environment, its rows grouped by the product systems of the catalogue. */
    private static Optional<Block> matrix(final DeploymentModel model, final EnvironmentMatrix matrix,
            final List<Environment> environments) {
        final boolean grouped = matrix.rows().stream().anyMatch(row -> row.system() != null);
        final List<List<Cell>> rows = new ArrayList<>();
        for (final EnvironmentMatrix.Row matrixRow : matrix.rows()) {
            final List<Cell> row = new ArrayList<>();
            if (grouped) {
                row.add(Cell.of(matrixRow.system() == null ? "" : matrixRow.system()));
            }
            row.add(Cell.of(matrixRow.application()));
            for (final Environment environment : environments) {
                row.add(matrixCell(model, environment.id(), matrixRow.application()));
            }
            rows.add(row);
        }
        final List<Text> columns = new ArrayList<>();
        if (grouped) {
            columns.add(Text.of(TextKey.COL_SYSTEM));
        }
        columns.add(Text.of(TextKey.COL_APPLICATION));
        environments.forEach(environment -> columns.add(Text.literal(environment.id())));
        return Block.Table.of(columns, rows);
    }

    /**
     * One table per group of environments with one row per environment, as a group under its title; a single table
     * without groups.
     */
    private static List<Block> grouped(final EnvironmentGroups layout, final List<Text> columns,
            final Function<String, List<Cell>> row) {
        final List<Block> blocks = new ArrayList<>();
        for (final EnvironmentGroups.Group group : layout.groups()) {
            final List<List<Cell>> rows = group.environments().stream().map(row).toList();
            Block.Table.of(columns, rows).ifPresent(table -> blocks.add(layout.grouped()
                ? new Block.Group(groupTitle(layout.basis(), group), List.of(table)) : table));
        }
        return blocks;
    }

    /** The title of a group of environments: what they share and how many there are. */
    private static Text groupTitle(final EnvironmentGroups.Basis basis, final EnvironmentGroups.Group group) {
        final String count = String.valueOf(group.environments().size());
        if (group.name() == null) {
            return Text.of(basis == EnvironmentGroups.Basis.CLUSTER ? TextKey.ENVIRONMENT_GROUP_WITHOUT_CLUSTER
                : TextKey.ENVIRONMENT_GROUP_FURTHER, count);
        }
        return Text.of(switch (basis) {
            case CLUSTER -> TextKey.ENVIRONMENT_GROUP_CLUSTER;
            case FOLDER -> TextKey.ENVIRONMENT_GROUP_FOLDER;
            default -> TextKey.ENVIRONMENT_GROUP;
        }, group.name(), count);
    }

    /**
     * The processes in the environments: per process its section on the page of its application, the application and
     * per environment what is delivered there, linked to the tree of resources and marked where it differs from the
     * environment before. From {@link EnvironmentGroups#THRESHOLD} environments on it is turned: one row per
     * environment, in groups, one column per process.
     */
    private static List<Block> processes(final SystemPageInput input, final EnvironmentGroups layout) {
        if (!layout.rotated()) {
            return processes(input).map(List::of).orElse(List.of());
        }
        final ProcessEnvironments processes = ProcessEnvironments.of(input.system().deployment(),
            input.system().catalog(), input.system().processLinks());
        if (processes.rows().isEmpty()) {
            return List.of();
        }
        final List<Text> columns = new ArrayList<>(List.of(Text.of(TextKey.COL_ENVIRONMENT)));
        processes.rows().forEach(process -> columns.add(Text.literal(process.application() + " · "
            + process.name())));
        final List<String> order = processes.environments().stream().map(Environment::id).toList();
        return grouped(layout, columns, environment -> {
            final List<Cell> row = new ArrayList<>(List.of(Cell.of(environment)));
            final int index = order.indexOf(environment);
            processes.rows().forEach(process -> {
                final EnvironmentMatrix.Cell cell = index < 0 ? null : process.cells().get(index);
                row.add(cell == null ? Cell.of("") : versionCell(cell, process.application()));
            });
            return row;
        });
    }

    private static Optional<Block> processes(final SystemPageInput input) {
        final DeploymentModel model = input.system().deployment();
        final ProcessEnvironments processes = ProcessEnvironments.of(model, input.system().catalog(),
            input.system().processLinks());
        final Map<String, String> pages = new HashMap<>();
        input.applications().stream().filter(application -> application.page() != null)
            .forEach(application -> pages.put(application.name(), application.page()));
        final List<List<Cell>> rows = new ArrayList<>();
        for (final ProcessEnvironments.Row process : processes.rows()) {
            final Cell name = Cell.of(process.name().equals(process.process()) ? process.name()
                : process.name() + " (" + process.process() + ")");
            final List<Cell> row = new ArrayList<>();
            row.add(pages.containsKey(process.application()) ? name.linked("page:" + pages.get(process.application())
                + "#" + ProcessSection.anchor(process.process(), null)) : name);
            row.add(Cell.of(process.application()));
            for (final EnvironmentMatrix.Cell cell : process.cells()) {
                row.add(cell == null ? Cell.of("") : versionCell(cell, process.application()));
            }
            rows.add(row);
        }
        final List<Text> columns = new ArrayList<>(List.of(Text.of(TextKey.COL_PROCESS),
            Text.of(TextKey.COL_APPLICATION)));
        processes.environments().forEach(environment -> columns.add(Text.literal(environment.id())));
        return Block.Table.of(columns, rows);
    }

    /** Charts and images of a delivery, linked to the tree of resources, marked where they differ. */
    private static Cell versionCell(final EnvironmentMatrix.Cell cell, final String application) {
        final List<String> parts = new ArrayList<>(cell.charts());
        cell.images().forEach(parts::add);
        final String text = String.join(" · ", parts);
        final Cell shown = cell.rendering() != Delivery.Rendering.RENDERED && parts.isEmpty()
            ? Cell.of(TextKey.DEPLOYMENT_NOT_RENDERED) : cell.differs() ? Cell.of(TextKey.VERSION_DIFFERS, text)
                : Cell.of(text);
        return shown.linked(DeploymentSections.treeLink(cell.environment(), application));
    }

    /** The rules of network and mesh at the connections, each environment linked to the tree of the caller. */
    private static Optional<Block> mesh(final DeploymentModel model) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final MeshCheck.MeshRule rule : model.meshRules()) {
            final TextKey kind = switch (rule.kind()) {
                case PERMISSION -> TextKey.MESH_PERMISSION;
                case EXTERNAL -> TextKey.MESH_EXTERNAL;
                case CONNECTION -> TextKey.MESH_CONNECTION;
                case NETWORK -> TextKey.MESH_NETWORK;
            };
            rows.add(List.of(Cell.of(rule.from()), Cell.of(rule.to()), Cell.of(rule.environment())
                .linked(DeploymentSections.treeLink(rule.environment(), rule.from())), Cell.of(kind),
                Cell.of(rule.text()), Cell.code(rule.resource())));
        }
        return Block.Table.of(List.of(Text.of(TextKey.COL_FROM), Text.of(TextKey.COL_TO),
            Text.of(TextKey.COL_ENVIRONMENT), Text.of(TextKey.COL_KIND), Text.of(TextKey.COL_RULE),
            Text.of(TextKey.COL_RULE_RESOURCE)), rows);
    }

    private static Cell matrixCell(final DeploymentModel model, final String environment, final String application) {
        final List<Delivery> deliveries = model.deliveries(environment, application);
        if (deliveries.isEmpty()) {
            return Cell.of("");
        }
        final List<String> parts = new ArrayList<>();
        boolean rendered = true;
        for (final Delivery delivery : deliveries) {
            parts.add(delivery.chart().name() + (delivery.chart().version().isEmpty() ? ""
                : " " + delivery.chart().version()));
            rendered &= delivery.rendering() == Delivery.Rendering.RENDERED;
            delivery.resources().stream().filter(resource -> application.equals(resource.application()))
                .map(Resource::concept).filter(ResourceConcept.Workload.class::isInstance)
                .map(concept -> ((ResourceConcept.Workload) concept).image())
                .filter(Objects::nonNull).map(image -> image.tag() == null ? image.name() : image.tag())
                .distinct().forEach(parts::add);
        }
        final Cell cell = rendered ? Cell.of(String.join(" · ", parts))
            : Cell.of(TextKey.DEPLOYMENT_NOT_RENDERED);
        return cell.linked(DeploymentSections.treeLink(environment, application));
    }

    /** The entries of the software catalogue: kind, name, product system, owner, file and links. */
    private static Optional<Section> catalog(final SystemPageInput input) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final CatalogEntry entry : input.system().catalog().entries()) {
            if (entry.kind() != CatalogEntry.Kind.LOCATION) {
                rows.add(List.of(Cell.of(entry.name()), Cell.of(entry.kind().name().toLowerCase(Locale.ROOT)),
                    Cell.of(input.system().catalog().systemTitle(entry.system())), Cell.of(entry.owner()),
                    Cell.code(entry.place()),
                    Cell.joined(entry.links().entrySet().stream().map(link -> Cell.of(link.getKey())
                        .linked(link.getValue())).toList())));
            }
        }
        sort(rows);
        return Block.Table.of(List.of(Text.of(TextKey.COL_ENTRY), Text.of(TextKey.COL_KIND),
            Text.of(TextKey.COL_SYSTEM), Text.of(TextKey.COL_OWNER), Text.of(TextKey.COL_FILE),
            Text.of(TextKey.COL_LINKS)), rows)
            .flatMap(table -> Section.of(SectionId.CATALOG, List.of(table), List.of()));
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
