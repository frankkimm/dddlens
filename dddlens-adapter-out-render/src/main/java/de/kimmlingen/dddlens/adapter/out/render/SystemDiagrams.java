package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.context.BoundedContext;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.context.InternalPartitionRelation;
import de.kimmlingen.dddlens.domain.model.TypeRef;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
                application.channels().stream().filter(MessageChannel::named).forEach(channel -> channels
                    .computeIfAbsent(channel.technology() + " " + channel.name(), key -> new Channel(channel.name(),
                        new TreeSet<>(), new TreeSet<>()))
                    .add(channel.flow(), application.name()));
            }
        }
        final Map<TypeRef, String> shortNames = new LinkedHashMap<>(SystemTexts.shortNames(types));
        web.forEach(type -> shortNames.computeIfPresent(type, (key, name) -> name + " (web)"));
        this.names = shortNames;
        system.participants().forEach(participant -> alias(participant.name()));
    }

    /**
     * A named message channel of the component diagram with the applications that send to it and receive from it.
     *
     * @param name      name of the channel
     * @param senders   sending applications
     * @param receivers receiving applications
     */
    private record Channel(String name, Set<String> senders, Set<String> receivers) {

        void add(final MessageChannel.Flow flow, final String application) {
            (flow == MessageChannel.Flow.OUT ? senders : receivers).add(application);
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
                application.databaseName().ifPresent(database -> lines.add("[" + application.name() + "] "
                    + application.database().accessText() + " -> [" + database + "]"));
            }
        }
        for (final Channel channel : channels.values()) {
            lines.add("[<pipe> " + channel.label() + "]");
            channel.senders().forEach(sender -> lines.add("[" + sender + "] -> [<pipe> " + channel.label() + "]"));
            channel.receivers().forEach(receiver -> lines.add("[<pipe> " + channel.label() + "] -> [" + receiver
                + "]"));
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
            channel.receivers().forEach(receiver -> lines.add(alias + " --> " + alias(receiver)));
        }
        return lines;
    }

    // ------------------------------------------------------------------------------------------------ nomnoml

    String componentsNomnoml() {
        final List<String> lines = new ArrayList<>(List.of("#direction: right", "#spacing: 120", "#padding: 16",
            "#.application: fill=#D5E8D4 bold", "#.notanalysed: fill=#F8CECC bold dashed",
            "#.frontend: fill=#DAE8FC bold", "#.partner: fill=#EAEAEA bold", LEGEND_STYLE));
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
        final Set<String> connected = new TreeSet<>();
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            final String arrow = relation.declared() ? "-->" : "->";
            final String label = relation.from().type() == null ? "" : names.get(relation.from().type()) + " ";
            final String target = relation.to().type() == null ? "[" + relation.to().participant() + "]"
                : "[<lollipop> " + names.get(relation.to().type()) + "]";
            lines.add("[" + relation.from().participant() + "] " + label + arrow + " " + target);
            if (relation.from().type() != null) {
                connected.add(relation.from().participant() + "\n" + relation.from().type().qualifiedName());
            }
        }
        for (final UsedInterface client : unresolved(connected)) {
            lines.add("[" + client.application() + "] " + names.get(client.client()) + " -> [<socket> "
                + names.get(client.client()) + "?]");
        }
        lines.addAll(databaseAndChannelsNomnoml());
        return String.join("\n", lines) + "\n";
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
        final Set<String> connected = new TreeSet<>();
        for (final InterfaceRelation relation : system.interfaceRelations()) {
            final String target = relation.to().type() == null ? alias(relation.to().participant())
                : interfaceAliases.getOrDefault(relation.to().type(), alias(relation.to().participant()));
            final String label = relation.from().type() == null ? "" : " : " + names.get(relation.from().type());
            lines.add(alias(relation.from().participant()) + " " + arrow(relation.declared() ? "..>" : "-->",
                relation.from().participant(), relation.to().participant()) + " " + target + label);
            if (relation.from().type() != null) {
                connected.add(relation.from().participant() + "\n" + relation.from().type().qualifiedName());
            }
        }
        int open = 0;
        for (final UsedInterface client : unresolved(connected)) {
            open++;
            lines.add("interface \"" + names.get(client.client()) + "?\" <<unresolved>> as u" + open);
            lines.add(alias(client.application()) + " --> u" + open);
        }
        lines.addAll(databaseAndChannelsPlantUml());
        lines.addAll(plantUmlLegend("legend.application", componentsLegendTexts()));
        lines.add("@enduml");
        return String.join("\n", lines) + "\n";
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
