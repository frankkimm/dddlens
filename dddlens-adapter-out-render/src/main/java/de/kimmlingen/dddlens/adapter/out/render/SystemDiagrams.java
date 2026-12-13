package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.context.BoundedContext;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.context.InternalPartitionRelation;
import de.kimmlingen.dddlens.domain.deployment.MeshCheck;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ChannelAssignment;
import de.kimmlingen.dddlens.domain.system.ConceptualRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation.Origin;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.system.UsedInterface;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Text of the two diagrams of the system overview in nomnoml and PlantUML. Everything is sorted by name, so the same
 * system gives the same text.
 *
 * <ul>
 * <li>Component diagram: applications and external systems, each offered interface as lollipop of its application,
 * each client as connection to the interface it uses; clients without target end in an open socket.</li>
 * <li>Context map: bounded contexts and external systems with one arrow per pair from downstream ({@code D}) to
 * upstream ({@code U}), labelled with the kind; suggested kinds are dashed and marked.</li>
 * </ul>
 * Connections and relationships declared in the workspace file are dashed in the component diagram.
 */
final class SystemDiagrams {

    /** Style class of the legend box. */
    private static final String LEGEND_CLASS = "LG";

    private static final String LEGEND_STYLE = "#." + LEGEND_CLASS + ":fill=#FFFFFF italic";

    /** Kinds of boxes in the order of the legend. */
    private static final List<String> STYLES = List.of("application", "notanalysed", "frontend", "partner",
        "database", "planned");

    private static final Map<String, String> COLORS = Map.of("application", "#D5E8D4", "notanalysed", "#F8CECC",
        "frontend", "#DAE8FC", "partner", "#EAEAEA", "database", "#FFF2CC", "planned", "#F5F5F5");

    private static final String PLANNED_STYLE = "#.planned: fill=#F5F5F5 stroke=#9E9E9E dashed";

    /** Clients: the classes of an application that call interfaces of others. */
    private static final String CLIENT_STYLE = "#.client: fill=#FFFFFF";

    private static final String CORE_COLOR = "#A9D18E";

    private static final String SHARED_COLOR = "#FFF2CC";

    private static final String SHARED_STYLE = "#.shared: fill=" + SHARED_COLOR + " bold";

    private final SystemModel system;
    private final SystemTexts texts;
    private final Map<TypeRef, String> names;
    private final Map<String, String> aliases = new LinkedHashMap<>();
    private final Set<String> foundDatabases = new TreeSet<>();
    private final Map<String, Channel> channels = new java.util.TreeMap<>();
    private final Set<TypeRef> web = new TreeSet<>();

    SystemDiagrams(final SystemModel system, final SystemTexts texts) {
        this.system = system;
        this.texts = texts;
        final List<TypeRef> types = new ArrayList<>();
        for (final SystemParticipant participant : system.participants()) {
            if (participant instanceof ApplicationParticipant application) {
                application.offered().forEach(offered -> types.add(offered.type()));
                application.offered().stream().filter(offered -> offered.kind() == InterfaceKind.WEB)
                    .forEach(offered -> web.add(offered.type()));
                application.clients().forEach(client -> types.add(client.client()));
                application.databaseName().ifPresent(foundDatabases::add);
                application.channels().stream().filter(MessageChannel::named).forEach(channel -> channel(
                    application.name(), channel).add(channel, application.name()));
            }
        }
        // external systems meet the applications at the contract channels the workspace lets them use
        system.channelRelations().stream().filter(relation -> relation.contractChannel() != null)
            .forEach(relation -> {
                final Channel channel = channels.get(CONTRACT + relation.contractChannel());
                if (channel != null) {
                    channel.senders().add(relation.from());
                    channel.receivers().computeIfAbsent(relation.to(), key -> new TreeSet<>());
                    if (relation.subscription() != null) {
                        channel.receivers().get(relation.to()).add(relation.subscription());
                    }
                }
            });
        final Map<TypeRef, String> shortNames = new LinkedHashMap<>(SystemTexts.shortNames(types));
        web.forEach(type -> shortNames.computeIfPresent(type, (key, name) -> name + " (web)"));
        this.names = shortNames;
        system.participants().forEach(participant -> alias(participant.name()));
    }

    /** Start of the key of a channel drawn as its contract channel. */
    private static final String CONTRACT = "contract ";

    /**
     * The node a channel of an application is drawn as: its contract channel, labelled with the title of that, or
     * else its own name.
     */
    private Channel channel(final String application, final MessageChannel code) {
        final Optional<ChannelAssignment> assignment = system.contracts().assignment(application, code.name());
        if (assignment.isEmpty()) {
            return channels.computeIfAbsent(code.technology() + " " + code.name(), key -> new Channel(code.name(),
                new TreeSet<>(), new TreeMap<>(), new TreeSet<>()));
        }
        final String key = assignment.get().specification() + "#" + assignment.get().contractChannel();
        final String title = system.contracts().channel(assignment.get().specification(),
            assignment.get().contractChannel()).map(ContractChannel::title).filter(text -> text != null
                && !text.isBlank()).orElse(assignment.get().contractChannel());
        return channels.computeIfAbsent(CONTRACT + key, ignored -> new Channel(title, new TreeSet<>(),
            new TreeMap<>(), new TreeSet<>()));
    }

    /**
     * A named message channel of the component diagram with the participants that send to it and receive from it.
     *
     * @param name          name of the channel, or the title of its contract channel
     * @param senders       sending participants
     * @param receivers     receiving participants with the queues or subscriptions they read through
     * @param distributions how the senders hand messages on, per profile where it differs
     */
    private record Channel(String name, Set<String> senders, Map<String, Set<String>> receivers,
            Set<String> distributions) {

        void add(final MessageChannel channel, final String application) {
            if (channel.flow() == MessageChannel.Flow.OUT) {
                senders.add(application);
                if (channel.destination() != null) {
                    channel.destination().distribution().forEach((profile, kind) -> distributions.add(
                        (profile.isEmpty() ? "" : profile + ": ") + kind.name().toLowerCase(java.util.Locale.ROOT)
                            .replace('_', '-')));
                }
            } else {
                receivers.computeIfAbsent(application, key -> new TreeSet<>()).addAll(channel.subscriptions());
            }
        }

        /**
         * The name without characters that nomnoml reads as syntax.
         */
        String label() {
            return name.replaceAll("[\\[\\]|;#]", "_");
        }
    }

    /**
     * Lines of the component diagram in nomnoml for the databases found in the code and the message channels.
     */
    private List<String> databaseAndChannelsNomnoml() {
        final List<String> lines = new ArrayList<>();
        for (final SystemParticipant participant : system.participants()) {
            if (participant instanceof ApplicationParticipant application && application.database() != null) {
                // the technology stands at the database, where only this line ends, not at the application
                application.databaseName().ifPresent(database -> lines.add("[" + application.name() + "] -> "
                    + application.database().accessText() + " [" + database + "]"));
            }
        }
        for (final Channel channel : channels.values()) {
            lines.add("[<pipe> " + channel.label() + "]");
            channel.senders().forEach(sender -> lines.add("[" + sender + "] -> [<pipe> " + channel.label() + "]"));
            channel.receivers().forEach((receiver, queues) -> lines.add("[<pipe> " + channel.label() + "] -> "
                + (queues.isEmpty() ? "" : String.join(", ", queues).replaceAll("[\\[\\]|;#]", "_") + " ") + "["
                + receiver + "]"));
        }
        return lines;
    }

    /**
     * Lines of the component diagram in PlantUML for the databases found in the code and the message channels.
     */
    private List<String> databaseAndChannelsPlantUml() {
        final List<String> lines = new ArrayList<>();
        for (final SystemParticipant participant : system.participants()) {
            if (participant instanceof ApplicationParticipant application && application.database() != null) {
                application.databaseName().ifPresent(database -> lines.add(alias(application.name()) + " --> "
                    + alias(database) + " : " + application.database().accessText()));
            }
        }
        int index = 0;
        for (final Channel channel : channels.values()) {
            index++;
            final String alias = "q" + index;
            lines.add("queue \"" + channel.name() + "\" as " + alias);
            channel.senders().forEach(sender -> lines.add(alias(sender) + " --> " + alias));
            channel.receivers().forEach((receiver, queues) -> lines.add(alias + " --> " + alias(receiver)
                + (queues.isEmpty() ? "" : " : " + String.join(", ", queues))));
        }
        return lines;
    }

    // ------------------------------------------------------------------------------------------------ nomnoml

    String componentsNomnoml() {
        final List<String> lines = new ArrayList<>(List.of("#direction: right", "#spacing: 120", "#padding: 16",
            "#.application: fill=#D5E8D4 bold", "#.notanalysed: fill=#F8CECC bold dashed",
            "#.frontend: fill=#DAE8FC bold", "#.partner: fill=#EAEAEA bold", CLIENT_STYLE, LEGEND_STYLE));
        if (planned()) {
            lines.add(lines.size() - 1, PLANNED_STYLE);
        }
        lines.addAll(nomnomlLegend("application", "legend.application", componentsLegendTexts()));
        for (final SystemParticipant participant : system.participants()) {
            lines.add("[<" + style(participant) + "> " + label(participant, false) + "]");
            if (participant instanceof ApplicationParticipant application) {
                for (final TypeRef offered : offeredTypes(application)) {
                    lines.add("[" + participant.name() + "] - [<lollipop> " + names.get(offered) + "]");
                }
            }
        }
        // The clients are boxes of their own between their application and the interfaces they use: a label at the
        // start of the edge would lie under the lines of the other clients of the same application.
        final Set<String> offeredNames = new HashSet<>();
        system.participants().stream().filter(ApplicationParticipant.class::isInstance)
            .forEach(participant -> offeredTypes((ApplicationParticipant) participant)
                .forEach(offered -> offeredNames.add(shortName(offered))));
        final Set<String> clients = new TreeSet<>();
        final Set<String> connected = new TreeSet<>();
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            final String arrow = relation.declared() ? "-->" : "->";
            final String target = relation.to().type() == null ? "[" + relation.to().participant() + "]"
                : "[<lollipop> " + names.get(relation.to().type()) + "]";
            if (relation.from().type() == null) {
                lines.add("[" + relation.from().participant() + "] " + arrow + meshNomnoml(relation) + " " + target);
            } else {
                final String client = clientNode(relation.from().type(), offeredNames);
                if (clients.add(relation.from().participant() + "\n" + client)) {
                    lines.add("[" + relation.from().participant() + "] - " + client);
                }
                lines.add(client + " " + arrow + meshNomnoml(relation) + " " + target);
                connected.add(relation.from().participant() + "\n" + relation.from().type().qualifiedName());
            }
        }
        for (final UsedInterface client : unresolved(connected)) {
            final String node = clientNode(client.client(), offeredNames);
            if (clients.add(client.application() + "\n" + node)) {
                lines.add("[" + client.application() + "] - " + node);
            }
            lines.add(node + " -> [<socket> " + names.get(client.client()) + "?]");
        }
        lines.addAll(databaseAndChannelsNomnoml());
        return String.join("\n", lines) + "\n";
    }

    /** The rules of network and mesh at a connection as label at the end of its edge in nomnoml. */
    private String meshNomnoml(final InterfaceRelation relation) {
        final List<String> label = meshLabel(relation);
        return label.isEmpty() ? "" : " " + String.join(" / ", label).replaceAll("[\\[\\]|;#]", " ").strip()
            .replaceAll(" {2,}", " ");
    }

    /** The rules of network and mesh at a connection as label of its edge in PlantUML. */
    private String meshPlantUml(final InterfaceRelation relation) {
        final List<String> label = meshLabel(relation);
        return label.isEmpty() ? "" : " : " + String.join("\\n", label).replace("\"", "'");
    }

    private List<String> meshLabel(final InterfaceRelation relation) {
        return system.deployment() == null ? List.of() : MeshCheck.label(system.deployment().meshRules(),
            relation.from().participant(), relation.to().participant());
    }

    /** The box of a client in the component diagram; named apart from an offered interface of the same name. */
    private String clientNode(final TypeRef client, final Set<String> offeredNames) {
        final String name = shortName(client);
        return "[<client> " + (offeredNames.contains(name) ? name + " (client)" : name) + "]";
    }

    /** The short name of a type; its simple name if the system gave it none, e.g. a service of a frontend. */
    private String shortName(final TypeRef type) {
        return names.getOrDefault(type, type.simpleName());
    }

    String contextMapNomnoml() {
        final List<String> lines = new ArrayList<>(List.of("#direction: right", "#spacing: 120", "#padding: 16",
            "#.context: fill=#D5E8D4 bold", "#.notanalysed: fill=#F8CECC bold dashed",
            "#.frontend: fill=#DAE8FC bold", "#.partner: fill=#EAEAEA bold", LEGEND_STYLE));
        if (classified(Classification.CORE)) {
            lines.add(lines.size() - 1, "#.core: fill=" + CORE_COLOR + " bold");
        }
        if (planned()) {
            lines.add(lines.size() - 1, PLANNED_STYLE);
        }
        if (framed()) {
            lines.add(lines.size() - 1, SHARED_STYLE);
        }
        lines.addAll(nomnomlLegend("context", "legend.context", contextMapLegendTexts()));
        for (final SystemParticipant participant : system.participants()) {
            if (foundDatabases.contains(participant.name())) {
                continue;
            }
            if (participant instanceof ApplicationParticipant application && application.framed()) {
                lines.addAll(frameNomnoml(application));
            } else {
                lines.add("[<" + contextStyle(participant) + "> " + label(participant, true) + "]");
            }
        }
        for (final ContextRelation relation : system.contextRelations()) {
            final String kind = texts.shortKind(relation);
            lines.add("[" + relation.downstream() + "] D " + (relation.origin() == Origin.SUGGESTED ? "-->" : "->")
                + " U" + (kind.isEmpty() ? "" : " " + kind) + " [" + relation.upstream() + "]");
        }
        for (final ConceptualRelation relation : system.conceptualRelations()) {
            lines.add("[" + relation.from() + "] " + texts.get("concepts") + " --> [" + relation.to() + "]");
        }
        return String.join("\n", lines) + "\n";
    }

    /**
     * An application with several bounded contexts as frame: its bounded contexts and the relationships between
     * them inside. nomnoml connects other systems only with the frame.
     */
    private List<String> frameNomnoml(final ApplicationParticipant application) {
        final List<String> lines = new ArrayList<>();
        lines.add("[<frame> " + application.name() + " |");
        for (final BoundedContext context : application.boundedContexts()) {
            final String style = context.sharedKernel() ? "shared"
                : context.classification() == Classification.CORE ? "core" : "context";
            lines.add("[<" + style + "> " + context.name() + (context.classification() == null ? ""
                : " | «" + context.classification().fileName() + "»") + "]");
        }
        for (final InternalPartitionRelation relation : application.contextRelations()) {
            lines.add("[" + relation.downstream() + "] " + (relation.kind() == null ? ""
                : SystemTexts.abbreviation(relation.kind()) + " ") + "-> [" + relation.upstream() + "]");
        }
        lines.add("]");
        return lines;
    }

    private boolean framed() {
        return system.participants().stream().anyMatch(participant -> participant instanceof ApplicationParticipant
            application && application.framed());
    }

    // ------------------------------------------------------------------------------------------------ legend

    /**
     * Legend of the kinds of boxes used, followed by the explanations of the arrows and labels.
     *
     * @param analysedStyle style class of analysed applications in the diagram
     * @param explanations  text entries
     * @return lines of the legend box
     */
    private List<String> nomnomlLegend(final String analysedStyle, final String analysedText,
            final List<String> explanations) {
        final List<String> lines = new ArrayList<>();
        lines.add("[<" + LEGEND_CLASS + "> " + texts.get("legend") + " |");
        for (final String style : usedStyles("context".equals(analysedStyle))) {
            lines.add("[<" + ("application".equals(style) ? analysedStyle : style) + "> "
                + texts.get("application".equals(style) ? analysedText : "legend." + style) + "]");
        }
        if (!explanations.isEmpty()) {
            lines.add("|");
            lines.addAll(explanations);
        }
        lines.add("]");
        return lines;
    }

    private List<String> plantUmlLegend(final String analysedText, final List<String> explanations) {
        final List<String> lines = new ArrayList<>();
        lines.add("legend top left");
        lines.add("|= " + texts.get("legend") + " |");
        for (final String style : usedStyles("legend.context".equals(analysedText))) {
            lines.add("|<" + COLORS.get(style) + "> " + texts.get("application".equals(style) ? analysedText
                : "legend." + style) + " |");
        }
        explanations.forEach(text -> lines.add("| " + text + " |"));
        lines.add("endlegend");
        return lines;
    }

    /**
     * Kinds of boxes used; the context map leaves out the databases found in the code.
     */
    private List<String> usedStyles(final boolean contextMap) {
        final Set<String> used = new java.util.HashSet<>();
        system.participants().stream().filter(participant -> !contextMap
            || !foundDatabases.contains(participant.name())).forEach(participant -> used.add(style(participant)));
        return STYLES.stream().filter(used::contains).toList();
    }

    private List<String> componentsLegendTexts() {
        final List<String> texts = new ArrayList<>();
        if (system.interfaceRelations().stream().anyMatch(relation -> !relation.declared())) {
            texts.add(this.texts.get("legend.derived"));
        }
        if (system.interfaceRelations().stream().anyMatch(InterfaceRelation::declared)) {
            texts.add(this.texts.get("legend.declared"));
        }
        if (!unresolved(connectedClients()).isEmpty()) {
            texts.add(this.texts.get("legend.open"));
        }
        if (!web.isEmpty()) {
            texts.add(this.texts.get("legend.web"));
        }
        if (!channels.isEmpty()) {
            texts.add(this.texts.get("legend.channel"));
            channels.values().stream().filter(channel -> !channel.distributions().isEmpty())
                .forEach(channel -> texts.add(channel.name() + ": " + String.join(", ", channel.distributions())));
        }
        return texts;
    }

    private List<String> contextMapLegendTexts() {
        final List<String> texts = new ArrayList<>();
        if (!system.contextRelations().isEmpty()) {
            texts.add(this.texts.get("legend.upstream"));
            texts.add(this.texts.get("legend.downstream"));
            system.contextRelations().stream().map(ContextRelation::kind).filter(java.util.Objects::nonNull)
                .distinct().sorted().forEach(kind -> texts.add(SystemTexts.abbreviation(kind) + " — "
                    + kind.label()));
            if (system.contextRelations().stream().anyMatch(relation -> relation.origin() == Origin.SUGGESTED)) {
                texts.add(this.texts.get("legend.suggested"));
            }
        }
        for (final Classification classification : Classification.values()) {
            if (classified(classification)) {
                texts.add(this.texts.get("classification." + classification.fileName()));
            }
        }
        if (framed()) {
            texts.add(this.texts.get("legend.frame"));
        }
        if (system.participants().stream().anyMatch(participant -> participant instanceof ApplicationParticipant
            application && application.boundedContexts().stream().anyMatch(BoundedContext::sharedKernel))) {
            texts.add(this.texts.get("legend.shared"));
        }
        if (!system.conceptualRelations().isEmpty()) {
            texts.add(this.texts.get("legend.conceptual"));
        }
        return texts;
    }

    /**
     * Name of a participant as nomnoml node; additions go into a second compartment, because nomnoml identifies a
     * node by its first compartment and the edges name the participant only.
     */
    private String label(final SystemParticipant participant, final boolean contextMap) {
        final List<String> additions = additions(participant, contextMap);
        return additions.isEmpty() ? participant.name() : participant.name() + " | " + String.join(" ", additions);
    }

    private List<String> additions(final SystemParticipant participant, final boolean contextMap) {
        final List<String> additions = new ArrayList<>();
        if (contextMap && participant.classification() != null) {
            additions.add("«" + participant.classification().fileName() + "»");
        }
        if (planned(participant)) {
            additions.add("(" + texts.get("planned") + ")");
        }
        return additions;
    }

    private String contextStyle(final SystemParticipant participant) {
        if (participant instanceof ApplicationParticipant application && application.analysed()) {
            return application.classification() == Classification.CORE ? "core" : "context";
        }
        return style(participant);
    }

    private boolean classified(final Classification classification) {
        return system.participants().stream().anyMatch(participant -> participant.classification() == classification);
    }

    private boolean planned() {
        return system.participants().stream().anyMatch(SystemDiagrams::planned);
    }

    private static boolean planned(final SystemParticipant participant) {
        return participant instanceof ExternalParticipant external && external.system().planned();
    }

    private Set<String> connectedClients() {
        final Set<String> connected = new TreeSet<>();
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            if (relation.from().type() != null) {
                connected.add(relation.from().participant() + "\n" + relation.from().type().qualifiedName());
            }
        }
        return connected;
    }

    // ----------------------------------------------------------------------------------------------- PlantUML

    String componentsPlantUml() {
        final List<String> lines = new ArrayList<>(List.of("@startuml", "skinparam componentStyle rectangle",
            "left to right direction", "title " + texts.get("components")));
        final Map<TypeRef, String> interfaceAliases = new LinkedHashMap<>();
        for (final SystemParticipant participant : system.participants()) {
            if ("database".equals(style(participant))) {
                lines.add("database \"" + plantUmlLabel(participant) + "\" as " + alias(participant.name())
                    + color(participant));
                continue;
            }
            lines.add("component \"" + plantUmlLabel(participant) + "\"" + stereotype(participant) + " as "
                + alias(participant.name()) + color(participant));
            if (participant instanceof ApplicationParticipant application) {
                for (final TypeRef offered : offeredTypes(application)) {
                    final String alias = interfaceAliases.computeIfAbsent(offered,
                        type -> "i" + (interfaceAliases.size() + 1));
                    lines.add("interface \"" + names.get(offered) + "\" as " + alias);
                    lines.add(alias(participant.name()) + " -- " + alias);
                }
            }
        }
        // the clients are components of their own between their application and the interfaces they use, as in the
        // nomnoml form: labels on the lines of one application would lie on top of each other
        final Map<String, String> clientAliases = new LinkedHashMap<>();
        final Set<String> connected = new TreeSet<>();
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            final String target = relation.to().type() == null ? alias(relation.to().participant())
                : interfaceAliases.getOrDefault(relation.to().type(), alias(relation.to().participant()));
            final String from = relation.from().type() == null ? alias(relation.from().participant())
                : clientAlias(relation.from().participant(), relation.from().type(), clientAliases, lines);
            lines.add(from + " " + arrow(relation.declared() ? "..>" : "-->", relation.from().participant(),
                relation.to().participant()) + " " + target + meshPlantUml(relation));
            if (relation.from().type() != null) {
                connected.add(relation.from().participant() + "\n" + relation.from().type().qualifiedName());
            }
        }
        int open = 0;
        for (final UsedInterface client : unresolved(connected)) {
            open++;
            lines.add("interface \"" + shortName(client.client()) + "?\" <<unresolved>> as u" + open);
            lines.add(clientAlias(client.application(), client.client(), clientAliases, lines) + " --> u" + open);
        }
        lines.addAll(databaseAndChannelsPlantUml());
        lines.addAll(plantUmlLegend("legend.application", componentsLegendTexts()));
        lines.add("@enduml");
        return String.join("\n", lines) + "\n";
    }

    /** The component of a client in PlantUML, declared and tied to its application at first use. */
    private String clientAlias(final String application, final TypeRef client, final Map<String, String> aliases,
            final List<String> lines) {
        final String key = application + "\n" + client.qualifiedName();
        final String known = aliases.get(key);
        if (known != null) {
            return known;
        }
        final String alias = "c" + (aliases.size() + 1);
        aliases.put(key, alias);
        lines.add("component \"" + shortName(client) + "\" <<client>> as " + alias);
        lines.add(alias(application) + " -- " + alias);
        return alias;
    }

    String contextMapPlantUml() {
        final List<String> lines = new ArrayList<>(List.of("@startuml", "left to right direction",
            "title " + texts.get("contextMap")));
        for (final SystemParticipant participant : system.participants()) {
            if (foundDatabases.contains(participant.name())) {
                continue;
            }
            if (participant instanceof ApplicationParticipant application && application.framed()) {
                lines.add("rectangle \"" + application.name() + "\" <<application>> as " + alias(application.name())
                    + " {");
                for (final BoundedContext context : application.boundedContexts()) {
                    lines.add("  rectangle \"" + context.name() + "\" <<" + (context.sharedKernel() ? "shared kernel"
                        : "bounded context") + ">>" + (context.classification() == null ? ""
                            : " <<" + context.classification().fileName() + ">>") + " as "
                        + contextAlias(application.name(), context.name()) + " " + (context.sharedKernel()
                            ? SHARED_COLOR : context.classification() == Classification.CORE ? CORE_COLOR + ";line.bold"
                                : "#D5E8D4"));
                }
                for (final InternalPartitionRelation relation : application.contextRelations()) {
                    lines.add("  " + contextAlias(application.name(), relation.downstream()) + " --> "
                        + contextAlias(application.name(), relation.upstream()) + (relation.kind() == null ? ""
                            : " : " + SystemTexts.abbreviation(relation.kind())));
                }
                lines.add("}");
            } else {
                lines.add("rectangle \"" + plantUmlLabel(participant) + "\"" + contextStereotype(participant) + " as "
                    + alias(participant.name()) + contextColor(participant));
            }
        }
        for (final ContextRelation relation : system.contextRelations()) {
            final String kind = texts.shortKind(relation);
            final boolean suggested = relation.origin() == Origin.SUGGESTED;
            lines.add(anchor(relation.downstream(), relation.upstream(), true) + " \"D\" "
                + arrow(suggested ? "..>" : "-->", relation.downstream(), relation.upstream()) + " \"U\" "
                + anchor(relation.downstream(), relation.upstream(), false)
                + (kind.isEmpty() ? "" : " : " + (suggested ? "//" + kind + "//" : kind)));
        }
        for (final ConceptualRelation relation : system.conceptualRelations()) {
            lines.add((relation.fromPartition() == null ? alias(relation.from())
                : contextAlias(relation.from(), relation.fromPartition())) + " "
                + arrow("..>", relation.from(), relation.to()) + " " + alias(relation.to()) + " : "
                + texts.get("concepts"));
        }
        lines.addAll(plantUmlLegend("legend.context", contextMapLegendTexts()));
        lines.add("@enduml");
        return String.join("\n", lines) + "\n";
    }

    // ---------------------------------------------------------------------------------------------- helpers

    private List<UsedInterface> unresolved(final Set<String> connected) {
        final List<UsedInterface> result = new ArrayList<>();
        for (final SystemParticipant participant : system.participants()) {
            if (participant instanceof ApplicationParticipant application) {
                application.clients().stream()
                    .filter(client -> !connected.contains(client.application() + "\n"
                        + client.client().qualifiedName()))
                    .filter(client -> result.stream().noneMatch(other -> other.client().equals(client.client())
                        && other.application().equals(client.application())))
                    .forEach(result::add);
            }
        }
        return result;
    }

    private static Set<TypeRef> offeredTypes(final ApplicationParticipant application) {
        final Set<TypeRef> types = new TreeSet<>();
        application.offered().stream().map(OfferedInterface::type).forEach(types::add);
        return types;
    }

    private String alias(final String participant) {
        return aliases.computeIfAbsent(participant, name -> "p" + (aliases.size() + 1));
    }

    private static String style(final SystemParticipant participant) {
        if (participant instanceof ExternalParticipant external) {
            if (external.system().planned()) {
                return "planned";
            }
            return switch (external.system().kind()) {
                case FRONTEND -> "frontend";
                case DATABASE -> "database";
                default -> "partner";
            };
        }
        return ((ApplicationParticipant) participant).analysed() ? "application" : "notanalysed";
    }

    private static String stereotype(final SystemParticipant participant) {
        return switch (style(participant)) {
            case "frontend" -> " <<frontend>>";
            case "partner" -> " <<partner>>";
            case "database" -> " <<database>>";
            case "notanalysed" -> " <<not analysed>>";
            case "planned" -> " <<" + ((ExternalParticipant) participant).system().kind().fileName()
                + ">> <<planned>>";
            default -> "";
        };
    }

    /**
     * PlantUML arrow; arrows to a planned system are pale and dashed.
     */
    private String arrow(final String arrow, final String source, final String target) {
        final boolean toPlanned = system.participants().stream().anyMatch(participant -> planned(participant)
            && (participant.name().equals(target) || participant.name().equals(source)));
        return toPlanned ? arrow.charAt(0) + "[#9E9E9E,dashed]" + arrow.substring(1) : arrow;
    }

    private String contextAlias(final String participant, final String context) {
        return alias(participant) + "_" + context.replaceAll("\\W", "_");
    }

    /**
     * End of a relationship of the context map in PlantUML: the bounded context all connections of the pair start or
     * end at, otherwise the participant.
     */
    private String anchor(final String downstream, final String upstream, final boolean fromSide) {
        final Set<String> contexts = new TreeSet<>();
        boolean whole = false;
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            if (relation.from().participant().equals(downstream) && relation.to().participant().equals(upstream)) {
                final String context = fromSide ? relation.from().context() : relation.to().context();
                if (context == null) {
                    whole = true;
                } else {
                    contexts.add(context);
                }
            }
        }
        final String participant = fromSide ? downstream : upstream;
        return !whole && contexts.size() == 1 ? contextAlias(participant, contexts.iterator().next())
            : alias(participant);
    }

    private String plantUmlLabel(final SystemParticipant participant) {
        return planned(participant) ? participant.name() + "\\n(" + texts.get("planned") + ")" : participant.name();
    }

    private static String contextStereotype(final SystemParticipant participant) {
        if (participant instanceof ApplicationParticipant application && application.analysed()) {
            return " <<bounded context>>" + (application.classification() == null ? ""
                : " <<" + application.classification().fileName() + ">>");
        }
        final String classification = participant.classification() == null ? ""
            : " <<" + participant.classification().fileName() + ">>";
        return stereotype(participant) + classification;
    }

    private static String contextColor(final SystemParticipant participant) {
        return participant instanceof ApplicationParticipant application && application.analysed()
            && application.classification() == Classification.CORE ? " " + CORE_COLOR + ";line.bold"
            : color(participant);
    }

    private static String color(final SystemParticipant participant) {
        return switch (style(participant)) {
            case "frontend" -> " #DAE8FC";
            case "partner" -> " #EAEAEA";
            case "database" -> " #FFF2CC";
            case "notanalysed" -> " #F8CECC";
            case "planned" -> " #F5F5F5;line.dashed;line:9E9E9E;text:757575";
            default -> " #D5E8D4";
        };
    }
}
