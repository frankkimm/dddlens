package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.ApplicationCard;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentView;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.SpecificationKeys;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceIndex;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.port.out.SourceFilePort;
import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiFinding;
import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiPaths;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.deployment.PropertyValues;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedRole;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.FrontendComponent;
import de.kimmlingen.dddlens.domain.frontend.FrontendReach;
import de.kimmlingen.dddlens.domain.frontend.FrontendService;
import de.kimmlingen.dddlens.domain.frontend.Route;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import de.kimmlingen.dddlens.domain.model.CodeFacts;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.StepCall;
import de.kimmlingen.dddlens.domain.source.SourceLinks;
import de.kimmlingen.dddlens.domain.system.ApiContract;
import de.kimmlingen.dddlens.domain.system.ContractChannelDrawing;
import de.kimmlingen.dddlens.domain.system.ContractOrigin;
import de.kimmlingen.dddlens.domain.system.ContractProvider;
import de.kimmlingen.dddlens.domain.system.ContractUser;
import de.kimmlingen.dddlens.domain.system.MatchStage;
import de.kimmlingen.dddlens.domain.system.MemberRef;
import de.kimmlingen.dddlens.domain.system.OperationEndpoint;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.ProcessLinks;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import de.kimmlingen.dddlens.domain.system.SystemContracts;
import de.kimmlingen.dddlens.domain.system.SystemGroups;
import de.kimmlingen.dddlens.domain.system.SystemMembership;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import de.kimmlingen.dddlens.domain.system.UseVia;
import de.kimmlingen.dddlens.domain.workspace.Frontend;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Assembles the views of the web UI from the outputs of the last runs and the index across the applications. The
 * browser shows the views as they are; every decision about what belongs where is made here.
 */
public class ViewAssemblyService {

    /** Above this number of types a part shows its roots, ports and use cases only. */
    static final int PART_DETAIL_LIMIT = 40;

    /** Hits listed per kind in the search; further hits are counted. */
    private static final int SEARCH_PER_KIND = 5;

    private static final Set<String> CODE_SOURCES = Set.of("CODE_MARKER_DLC", "JMOLECULES");

    private static final Set<String> MEMBER_RELATIONS = Set.of("CONTAINS", "IDENTIFIED_BY");

    /** Diagrams of the whole application: the domain overview, the overviews of the adapters, the modules, topics. */
    private static final Set<String> OVERVIEWS = Set.of("DOMAIN_OVERVIEW", "DOMAIN_AREAS", "DOMAIN_MODEL",
        "DOMAIN_TOPIC", "ADAPTER_IN_OVERVIEW", "ADAPTER_OUT_OVERVIEW", "MODULES");

    /** Diagrams that centre on one type: an aggregate, an area of the domain picture, an adapter. */
    private static final Set<String> TYPE_DIAGRAMS = Set.of("DOMAIN_AGGREGATE", "DOMAIN_AREA", "ADAPTER_IN_DETAIL",
        "ADAPTER_OUT_DETAIL");

    private static final String EMPTY_ROUTE = "-";

    /** Pages and reports of an output folder under the names dddlens gives them. */
    private static final List<String> OUTPUT_PAGES = List.of("architecture.html", "architektur.html", "index.html",
        "README.md", "report.html", "report.md", "rollenbericht.md");

    /** Markdown pages of diagrams in an output folder; they are no report. */
    private static final Set<String> DIAGRAM_PAGES = Set.of("diagrams.md", "diagramme.md");

    private static final String BUILD_LOG = "build.log";

    /** How many users of a component or service its drawing shows; the others count in one box. */
    private static final int DRAWN_USERS = 12;

    private final TextFilePort files;

    private final SourceFilePort sources;

    private final DeploymentSourceLocator copies;

    /**
     * Creates the service.
     *
     * @param files   to tell which files of the last full run exist
     * @param sources to find the source file of a type
     */
    public ViewAssemblyService(final TextFilePort files, final SourceFilePort sources) {
        this(files, sources, null);
    }

    /**
     * Creates the service with the files of the copies of the deliveries.
     *
     * @param files   to tell which files of the last full run exist and to read files of copies
     * @param sources to find the source file of a type
     * @param copies  to find a file in a copy of the deliveries; {@code null} without
     */
    public ViewAssemblyService(final TextFilePort files, final SourceFilePort sources,
            final DeploymentSourceLocator copies) {
        this.files = Objects.requireNonNull(files, "files");
        this.sources = Objects.requireNonNull(sources, "sources");
        this.copies = copies;
    }

    /**
     * Assembles a view.
     *
     * @param snapshot the read workspace
     * @param index    its index
     * @param query    which view
     * @return the view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application or element
     */
    public View assemble(final WorkspaceSnapshot snapshot, final WorkspaceIndex index, final ViewQuery query) {
        return switch (query) {
            case ViewQuery.Status ignored -> status(snapshot);
            case ViewQuery.System ignored -> system(snapshot);
            case ViewQuery.Application q -> application(snapshot, index, loaded(snapshot, q.application()));
            case ViewQuery.Types q -> types(snapshot, model(snapshot, q.application()), q);
            case ViewQuery.Part q -> part(snapshot, index, model(snapshot, q.application()), q.part());
            case ViewQuery.UseCase q -> useCase(snapshot, index, model(snapshot, q.application()), q.entry());
            case ViewQuery.Type q -> type(snapshot, index, model(snapshot, q.application()), q.type());
            case ViewQuery.Reach q -> reach(index, q);
            case ViewQuery.Interface q -> anInterface(snapshot, index, model(snapshot, q.application()), q.type());
            case ViewQuery.Search q -> new View.Search(q.query(), index.searchGroups(q.query(), q.all()
                ? Integer.MAX_VALUE : SEARCH_PER_KIND));
            // the state is chosen by the caller, which passes the snapshot of that state
            case ViewQuery.At q -> assemble(snapshot, index, q.query());
            case ViewQuery.Frontend q -> frontend(snapshot, index, q.frontend());
            case ViewQuery.Route q -> route(snapshot, index, q.frontend(), q.route());
            case ViewQuery.Operation q -> operation(snapshot, index, q.operation());
            case ViewQuery.Specification q -> specification(snapshot, index, q.specification());
            case ViewQuery.FrontendElement q -> frontendElement(snapshot, index, q.frontend(), q.element());
            case ViewQuery.Channels q -> channels(snapshot, q.application());
            case ViewQuery.ContractChannels ignored -> contractChannels(snapshot);
            case ViewQuery.ContractChannel q -> contractChannel(snapshot, q.channel());
            case ViewQuery.Processes q -> ProcessViews.processes(model(snapshot, q.application()));
            case ViewQuery.Process q -> ProcessViews.process(model(snapshot, q.application()), q.process(),
                snapshot.system() == null ? List.of() : snapshot.system().contractDetails(),
                snapshot.system() == null || snapshot.system().deployment() == null ? List.of()
                    : ProcessLinks.deliveries(snapshot.system().deployment().model(), q.application()),
                stepCalls(snapshot, q.application()));
            case ViewQuery.ProcessStep q -> ProcessViews.step(model(snapshot, q.application()), q.process(),
                q.element(), stepCalls(snapshot, q.application()));
            case ViewQuery.Performers q -> ProcessViews.performers(model(snapshot, q.application()));
            case ViewQuery.ProcessMap ignored -> processMap(snapshot);
            case ViewQuery.ProcessModel q -> ProcessViews.model(model(snapshot, q.application()), q.process(),
                files);
            case DeploymentQuery.Source q -> deploymentSource(snapshot, q);
            case DeploymentQuery.Tree q -> deploymentTree(snapshot, (DeploymentView.Tree) DeploymentViews.assemble(snapshot,
                q));
            case DeploymentQuery.Reachability q -> withEndpoints(snapshot, (DeploymentView.Reachability)
                DeploymentViews.assemble(snapshot, q));
            case DeploymentQuery.Properties q -> withSources(snapshot, (DeploymentView.Properties) DeploymentViews
                .assemble(snapshot, q));
            case DeploymentQuery q -> DeploymentViews.assemble(snapshot, q);
        };
    }

    /**
     * The properties with the lines in the sources of the application: the line of the configuration file that writes
     * a value and the member that reads a property, each with its page on the Git host at the analysed commit, and
     * whether the class of each reader has a view, so that a class outside the model is not linked to a missing page.
     */
    private DeploymentView.Properties withSources(final WorkspaceSnapshot snapshot,
            final DeploymentView.Properties view) {
        final Optional<LoadedApplication> loaded = snapshot.application(view.application().id());
        if (loaded.isEmpty() || loaded.get().model() == null) {
            return view;
        }
        final String repository = loaded.get().model().application().revisionRepository();
        final String commit = loaded.get().model().application().revisionCommit();
        final Optional<Path> root = sourceRoot(snapshot, loaded.get());
        final List<Path> folders = snapshot.workspace().sourceDirectories(loaded.get().application());
        final ExportedModel model = loaded.get().model();
        final List<DeploymentView.PropertyRow> rows = view.rows().stream().map(row -> new DeploymentView.PropertyRow(
            row.key(), row.channels(), row.values().stream().map(cell -> cell.withConfiguration(placeLink(
                cell.place(), repository, commit))).toList(), row.readers(), root.isEmpty() ? List.of()
                    : row.readers().stream().map(reader -> readerLink(reader, folders, root.get(), repository,
                        commit)).toList(), row.readers().stream().map(reader -> model.type(reader.id())
                            .or(() -> adapterOutsideScope(model, reader.id())).isPresent()).toList())).toList();
        return new DeploymentView.Properties(view.application(), view.environments(), rows, view.findings());
    }

    /** The folder the paths of the sources of an application are relative to: the copy of its repository. */
    private static Optional<Path> sourceRoot(final WorkspaceSnapshot snapshot, final LoadedApplication loaded) {
        final var project = loaded.application().project();
        final Optional<Path> fixed = project.fixedCopy(snapshot.workspace().checkouts());
        if (fixed.isPresent()) {
            return fixed;
        }
        if (project.repository() != null) {
            return Optional.of(snapshot.workspace().checkouts().resolve(project.repository().checkoutPath()));
        }
        return Optional.ofNullable(project.directory());
    }

    /**
     * The line of a place {@code <path>:<line>} of the configuration files, with its page on the Git host at the
     * analysed commit if the host is known.
     *
     * @param place      the place, the path in the repository of the application and the line
     * @param repository address of the repository of the application; {@code null} if unknown
     * @param commit     the analysed commit; {@code null} if unknown
     * @return the line; {@code null} if only the name of the file is known
     */
    static DeploymentView.SourceLink placeLink(final String place, final String repository,
            final String commit) {
        final int colon = place.lastIndexOf(':');
        if (colon < 1 || !place.substring(0, colon).contains("/")) {
            return null;
        }
        final String path = place.substring(0, colon);
        final int line = parseLine(place.substring(colon + 1));
        return new DeploymentView.SourceLink(repository == null ? "" : repository, null, commit, path, line,
            SourceLinks.hosted(repository, null, commit, path, line).orElse(null));
    }

    /** The line of the member that reads a property, or of its class, in the sources of the application. */
    private DeploymentView.SourceLink readerLink(final ElementRef reader, final List<Path> folders, final Path root,
            final String repository, final String commit) {
        final String type = reader.id().contains("$") ? reader.id().substring(0, reader.id().indexOf('$'))
            : reader.id();
        final Optional<Path> file = folders.stream().map(folder -> sources.locate(folder, type))
            .flatMap(Optional::stream).findFirst();
        final Path base = root.toAbsolutePath().normalize();
        if (file.isEmpty() || !file.get().toAbsolutePath().normalize().startsWith(base)) {
            return new DeploymentView.SourceLink(repository == null ? "" : repository, null, commit, "", 0, null);
        }
        final String path = base.relativize(file.get().toAbsolutePath().normalize()).toString().replace('\\', '/');
        final String member = reader.label().substring(reader.label().lastIndexOf('.') + 1);
        final int line = files.read(file.get()).map(text -> memberLine(text, reader.id(), member)).orElse(0);
        return new DeploymentView.SourceLink(repository == null ? "" : repository, null, commit, path, line,
            SourceLinks.hosted(repository, null, commit, path, line).orElse(null));
    }

    /**
     * The line that names a member after the declaration of its type; the line of the declaration if none does.
     *
     * @param text   the source
     * @param type   the qualified name of the type
     * @param member the member
     * @return the line from 1
     */
    static int memberLine(final String text, final String type, final String member) {
        final int declaration = SourceLocationService.declarationLine(text, type);
        final java.util.regex.Pattern named = java.util.regex.Pattern.compile("\\b" + java.util.regex.Pattern
            .quote(member) + "\\b");
        final String[] lines = text.split("\\R", -1);
        for (int index = Math.max(0, declaration - 1); index < lines.length; index++) {
            if (named.matcher(lines[index]).find()) {
                return index + 1;
            }
        }
        return declaration;
    }

    private static int parseLine(final String text) {
        try {
            return Math.max(0, Integer.parseInt(text));
        } catch (final NumberFormatException e) {
            return 0;
        }
    }

    /**
     * The contract channels of the last run with the participants sending to and receiving from them.
     */
    private View.ContractChannels contractChannels(final WorkspaceSnapshot snapshot) {
        final ExportedSystem system = snapshot.system();
        if (system == null) {
            return new View.ContractChannels(List.of());
        }
        return new View.ContractChannels(system.contractDetails().stream().map(detail -> {
            final List<View.ChannelEnd> senders = ends(snapshot, detail.key(), true);
            final List<View.ChannelEnd> receivers = ends(snapshot, detail.key(), false);
            return new View.ContractChannelRow(detail.key(), title(detail), detail.address(),
                detail.messages().size(), senders.stream().map(View.ChannelEnd::participant).distinct().toList(),
                receivers.stream().map(View.ChannelEnd::participant).distinct().toList());
        }).toList());
    }

    /**
     * One contract channel with its senders, receivers and findings.
     *
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} if the last run did not read it
     */
    private View.ContractChannel contractChannel(final WorkspaceSnapshot snapshot, final String key) {
        final ExportedSystem.ContractChannelDetail detail = Optional.ofNullable(snapshot.system())
            .flatMap(system -> system.contractChannel(key)).orElseThrow(() -> new DddlensException(
                DddlensException.UNKNOWN_REFERENCE, "Unknown contract channel " + key));
        final List<View.ChannelEnd> senders = ends(snapshot, key, true);
        final List<View.ChannelEnd> receivers = ends(snapshot, key, false);
        final List<View.Node> nodes = new ArrayList<>();
        final List<View.Edge> edges = new ArrayList<>();
        final ElementRef channel = new ElementRef(ElementRef.Kind.CONTRACT_CHANNEL, null, key, title(detail));
        if (detail.drawing() != null) {
            drawing(snapshot, channel, detail.drawing(), nodes, edges);
        } else {
            drawing(channel, detail.address(), senders, receivers, nodes, edges);
        }
        return new View.ContractChannel(key, title(detail), detail.description(), detail.address(),
            detail.messages(), detail.operations(), senders, receivers,
            snapshot.system().findings().stream().filter(finding -> finding.subject() != null
                && finding.subject().contains(key))
                .map(finding -> finding.category() + ": " + finding.message()).toList(),
            ways(snapshot, key), snapshot.workspace().system().output() == null ? List.of()
                : pictures(snapshot, snapshot.workspace().system().output(), SystemContracts.diagramName(
                    key.substring(0, key.indexOf('#')), key.substring(key.indexOf('#') + 1)), title(detail)),
            nodes, edges);
    }

    /**
     * The drawing of a contract channel as the diagrams show it: the use cases on the paths of handovers with the
     * tables between them, the sending participants with their adapters, the channel with its address and messages,
     * and the receiving participants with their adapters; each box leads to its page.
     */
    private static void drawing(final WorkspaceSnapshot snapshot, final ElementRef channel,
            final ContractChannelDrawing drawing, final List<View.Node> nodes, final List<View.Edge> edges) {
        final List<String> note = new ArrayList<>();
        if (drawing.address() != null) {
            note.add(drawing.address());
        }
        note.addAll(drawing.messages());
        nodes.add(new View.Node("channel", channel, channel.label(), note.isEmpty() ? null : String.join(" · ", note),
            null, "ROOT"));
        final Map<String, Set<String>> adapters = new LinkedHashMap<>();
        final Map<String, Boolean> external = new LinkedHashMap<>();
        for (final List<ContractChannelDrawing.End> ends : List.of(drawing.senders(), drawing.receivers())) {
            for (final ContractChannelDrawing.End end : ends) {
                final Set<String> names = adapters.computeIfAbsent(end.participant(),
                    ignored -> new TreeSet<>());
                external.putIfAbsent(end.participant(), end.external());
                if (end.adapter() != null) {
                    names.add(TypeRef.of(end.adapter()).simpleName());
                }
            }
        }
        drawing.steps().stream().filter(ContractChannelDrawing.Step::toParticipant).forEach(step -> {
            adapters.computeIfAbsent(step.to(), ignored -> new TreeSet<>());
            external.putIfAbsent(step.to(), false);
        });
        final Map<String, String> ids = new LinkedHashMap<>();
        adapters.forEach((participant, names) -> {
            final String id = "end" + ids.size();
            ids.put(participant, id);
            nodes.add(new View.Node(id, participant(snapshot, participant), participant,
                names.isEmpty() ? null : String.join(", ", names), null,
                Boolean.TRUE.equals(external.get(participant)) ? "EXTERNAL" : "APPLICATION"));
        });
        drawing.senders().stream().map(ContractChannelDrawing.End::participant).distinct().forEach(sender ->
            edges.add(new View.Edge(ids.get(sender), "channel", details(drawing.senders(), sender), false)));
        drawing.receivers().stream().map(ContractChannelDrawing.End::participant).distinct().forEach(receiver ->
            edges.add(new View.Edge("channel", ids.get(receiver), details(drawing.receivers(), receiver), false)));
        final Map<String, String> useCases = new LinkedHashMap<>();
        for (final ContractChannelDrawing.Step step : drawing.steps()) {
            final String from = useCase(nodes, useCases, step.application(), step.from());
            final String to = step.toParticipant() ? ids.get(step.to())
                : useCase(nodes, useCases, step.application(), step.to());
            edges.add(new View.Edge(from, to, step.table(), false));
        }
    }

    /** The box of a use case on a path of handovers, created on first use. */
    private static String useCase(final List<View.Node> nodes, final Map<String, String> useCases,
            final String application, final String type) {
        return useCases.computeIfAbsent(application + "\n" + type, unused -> {
            final String id = "useCase" + useCases.size();
            final ElementRef ref = ElementRef.type(application, type);
            nodes.add(new View.Node(id, ref, ref.label(), null, null, "USE_CASE"));
            return id;
        });
    }

    /** The details of the ends of a participant, e.g. how it hands messages on or the queues it reads through. */
    private static String details(final List<ContractChannelDrawing.End> ends, final String participant) {
        final Set<String> details = new TreeSet<>();
        ends.stream().filter(end -> end.participant().equals(participant))
            .forEach(end -> details.addAll(end.details()));
        return details.isEmpty() ? null : String.join(", ", details);
    }

    /**
     * The drawing of a contract channel from an export written before the drawing was part of it: the sending
     * adapters on the left, the channel in the middle and the receiving adapters on the right; each box leads to its
     * page, an adapter to its code. An end without an adapter in the model stands for its application or external
     * system.
     */
    private static void drawing(final ElementRef channel, final String address, final List<View.ChannelEnd> senders,
            final List<View.ChannelEnd> receivers, final List<View.Node> nodes, final List<View.Edge> edges) {
        nodes.add(new View.Node("channel", channel, channel.label(), address, null, "ROOT"));
        final Map<String, String> ids = new LinkedHashMap<>();
        for (final boolean sending : List.of(true, false)) {
            for (final View.ChannelEnd end : sending ? senders : receivers) {
                final ElementRef ref = end.adapter() == null ? end.participant() : end.adapter();
                final String id = ids.computeIfAbsent(ref.kind() + ":" + ref.application() + ":" + ref.id(),
                    unused -> {
                        final String created = "end" + ids.size();
                        nodes.add(new View.Node(created, ref, ref.label(), end.adapter() == null ? null
                            : end.participant().label(), null, end.participant().kind() == ElementRef.Kind.EXTERNAL
                                ? "EXTERNAL" : "APPLICATION"));
                        return created;
                    });
                final String label = end.channel().label() + (end.detail() == null ? "" : " (" + end.detail() + ")");
                edges.add(sending ? new View.Edge(id, "channel", label, false)
                    : new View.Edge("channel", id, label, false));
            }
        }
    }

    /**
     * The paths of handovers that lead to the sending channels of the applications assigned to a contract channel.
     */
    private static List<View.HandoverWay> ways(final WorkspaceSnapshot snapshot, final String key) {
        final List<View.HandoverWay> ways = new ArrayList<>();
        for (final ExportedSystem.Channel channel : snapshot.system().channels()) {
            if (channel.contractChannel() != null && key.equals(channel.specification() + "#"
                + channel.contractChannel()) && "out".equals(channel.direction())) {
                snapshot.application(channel.application()).map(LoadedApplication::model)
                    .ifPresent(model -> model.views().handoverPaths().stream()
                        .filter(path -> path.channel().equals(channel.name()))
                        .map(path -> way(channel.application(), path))
                        .filter(way -> !ways.contains(way)).forEach(ways::add));
            }
        }
        return ways;
    }

    /**
     * A path of handovers for the view, with the handovers from the triggers to the sender.
     */
    private static View.HandoverWay way(final String application, final ExportedViews.HandoverPath path) {
        final List<View.HandoverStep> steps = new ArrayList<>(path.handovers().stream()
            .map(handover -> new View.HandoverStep(new ElementRef(ElementRef.Kind.TABLE, null, handover.table(),
                handover.table()), ElementRef.useCase(application, handover.writer()),
                ElementRef.useCase(application, handover.reader()))).toList());
        Collections.reverse(steps);
        return new View.HandoverWay(ElementRef.application(application), channelRef(path.channel()),
            ElementRef.useCase(application, path.sender()), path.triggers().stream()
                .map(trigger -> ElementRef.useCase(application, trigger)).toList(),
            steps, path.messageTypes().stream().map(type -> ElementRef.type(application, type)).toList());
    }

    /** A channel in the code, leading to who writes and reads it. */
    private static ElementRef channelRef(final String name) {
        return new ElementRef(ElementRef.Kind.CHANNEL, null, name, name);
    }

    /**
     * The paths of handovers a use case is part of: as trigger, writer, reader or sender.
     */
    private static List<View.HandoverWay> ways(final LoadedApplication loaded, final String entry) {
        return loaded.model().views().handoverPaths().stream()
            .filter(path -> path.sender().equals(entry) || path.triggers().contains(entry)
                || path.handovers().stream().anyMatch(handover -> handover.writer().equals(entry)
                    || handover.reader().equals(entry)))
            .map(path -> way(loaded.name(), path)).toList();
    }

    /**
     * The label of a channel a use case sends to: its name, the contract channel it is assigned to and the types of
     * its messages, e.g. {@code orders.out → Order events (OrderPlaced)}; only the name without a system overview.
     */
    private static String channelLabel(final WorkspaceSnapshot snapshot, final String application,
            final String name) {
        if (snapshot.system() == null) {
            return name;
        }
        final List<ExportedSystem.Channel> code = snapshot.system().channels(application).stream()
            .filter(channel -> channel.name().equals(name) && "out".equals(channel.direction())).toList();
        final Set<String> contracts = new LinkedHashSet<>();
        final Set<String> types = new LinkedHashSet<>();
        for (final ExportedSystem.Channel channel : code) {
            if (channel.contractChannel() != null) {
                final String key = channel.specification() + "#" + channel.contractChannel();
                contracts.add(snapshot.system().contractChannel(key).map(ViewAssemblyService::title)
                    .orElse(channel.contractChannel()));
            }
            channel.messageTypes().forEach(type -> types.add(ElementRef.simple(type)));
        }
        return name + (contracts.isEmpty() ? "" : " → " + String.join(", ", contracts))
            + (types.isEmpty() ? "" : " (" + String.join(", ", types) + ")");
    }

    private static String title(final ExportedSystem.ContractChannelDetail detail) {
        return detail.title() == null || detail.title().isBlank() ? detail.name() : detail.title();
    }

    /**
     * The values of the key of a channel per environment the application is delivered to, as
     * {@code environment: value}; a value from a secret is never shown.
     */
    private static List<String> environmentValues(final ExportedSystem system, final String application,
            final String channel) {
        final List<String> result = new ArrayList<>();
        for (final PropertyValues property : system.deployment().model().properties()) {
            if (property.application().equals(application) && property.channels().contains(channel)) {
                property.values().forEach(value -> result.add(value.environment() + ": " + switch (value.source()) {
                    case SECRET -> "(secret " + value.holder() + ")";
                    case NONE -> "–";
                    default -> value.value() == null ? "" : value.value();
                }));
            }
        }
        return result;
    }

    /**
     * The ends of a contract channel on one side: the channels of the applications assigned to it, with the
     * distribution of a sender or the queue of a receiver, and the external systems connected over it.
     */
    private static List<View.ChannelEnd> ends(final WorkspaceSnapshot snapshot, final String key,
            final boolean sending) {
        final ExportedSystem system = snapshot.system();
        final List<View.ChannelEnd> ends = new ArrayList<>();
        final Set<String> applications = new LinkedHashSet<>();
        for (final ExportedSystem.Channel channel : system.channels()) {
            if (channel.contractChannel() != null && key.equals(channel.specification() + "#"
                + channel.contractChannel()) && "out".equals(channel.direction()) == sending) {
                applications.add(channel.application());
                final List<String> detail = sending ? channel.distribution() : channel.subscriptions();
                ends.add(new View.ChannelEnd(participant(snapshot, channel.application()),
                    channelRef(channel.name()),
                    detail.isEmpty() ? null : String.join(", ", detail), channel.basis(),
                    channel.adapter() == null ? null : ElementRef.type(channel.application(), channel.adapter()),
                    environmentValues(system, channel.application(), channel.name())));
            }
        }
        final Set<String> externals = new LinkedHashSet<>();
        for (final ExportedSystem.ChannelLink link : system.channelLinks()) {
            final String participant = sending ? link.from() : link.to();
            if (key.equals(link.contractChannel()) && !applications.contains(participant)
                && externals.add(participant + "\n" + link.subscription())) {
                ends.add(new View.ChannelEnd(participant(snapshot, participant),
                    new ElementRef(ElementRef.Kind.CONTRACT_CHANNEL, null, key, link.channel()),
                    sending ? null : link.subscription(), link.basis(), null, List.of()));
            }
        }
        return ends;
    }

    /**
     * The message channels of an application from the export of the system overview, with their contract channel.
     */
    private View.Channels channels(final WorkspaceSnapshot snapshot, final String application) {
        loaded(snapshot, application);
        final ExportedSystem system = snapshot.system();
        final List<View.ChannelRow> rows = new ArrayList<>();
        if (system != null) {
            for (final ExportedSystem.Channel channel : system.channels(application)) {
                rows.add(new View.ChannelRow(channel.name(), channel.technology(), channel.direction(),
                    channel.adapter() == null ? null : ElementRef.type(application, channel.adapter()),
                    channel.configKey(), channel.values().entrySet().stream()
                        .map(entry -> entry.getKey() + ": " + entry.getValue()).toList(),
                    channel.messageTypes().stream().map(type -> ElementRef.type(application, type)).toList(),
                    channel.contractChannel() == null ? null
                        : channel.specification() + "#" + channel.contractChannel(),
                    channel.basis(), channel.candidates(), channel.contractChannel() == null ? null
                        : system.contractChannel(channel.specification() + "#" + channel.contractChannel())
                            .map(ViewAssemblyService::title).orElse(channel.contractChannel())));
            }
        }
        return new View.Channels(ElementRef.application(application), rows,
            system == null ? List.of() : system.contractChannels());
    }

    /**
     * Returns the state when no workspace is open.
     *
     * @return the state
     */
    public View.Status closed() {
        return new View.Status(false, null, null, List.of(), List.of());
    }

    // ---------------------------------------------------------------------------------------------- status, system

    /**
     * Returns the state of the open workspace.
     *
     * @param snapshot the read workspace
     * @return the state
     */
    public View.Status status(final WorkspaceSnapshot snapshot) {
        return new View.Status(true, snapshot.name(), snapshot.workspace().file().toString(), cards(snapshot),
            snapshot.workspace().outputFolders().stream().map(Path::toString).toList(),
            snapshot.workspace().frontends().stream().map(Frontend::name).toList());
    }

    private List<ApplicationCard> cards(final WorkspaceSnapshot snapshot) {
        return snapshot.applications().values().stream().map(ViewAssemblyService::card).toList();
    }

    /**
     * Makes the card of an application.
     *
     * @param loaded the application with its outputs
     * @return the card
     */
    static ApplicationCard card(final LoadedApplication loaded) {
        final ExportedModel model = loaded.model();
        final boolean failed = loaded.record() != null && !loaded.record().successful();
        final ApplicationCard.State state;
        if (failed) {
            state = ApplicationCard.State.RUN_FAILED;
        } else if (model != null) {
            state = ApplicationCard.State.OK;
        } else {
            state = loaded.record() == null ? ApplicationCard.State.NEVER_RUN : ApplicationCard.State.EXPORT_MISSING;
        }
        final String version = model != null && model.application().version() != null
            ? model.application().version() : loaded.application().version();
        final String revision = model == null || model.application().revisionCommit() == null ? null
            : model.application().revisionCommit().substring(0, Math.min(7,
                model.application().revisionCommit().length()));
        return new ApplicationCard(ElementRef.application(loaded.name()), version, revision, loaded.exported(), state,
            failed ? loaded.record().stage().name() : null, failed ? loaded.record().message() : null,
            model == null ? null : metrics(loaded.name(), model), loaded.quick(), loaded.pending());
    }

    /**
     * Computes the key figures of a model export.
     *
     * @param application the name of the application
     * @param model       the export
     * @return types, types without role, findings, use cases and the figures of the code
     */
    static ApplicationCard.Metrics metrics(final String application, final ExportedModel model) {
        final int withoutRole = (int) model.types().stream().filter(type -> type.roles().isEmpty()).count();
        final int errors = (int) model.findings().stream().filter(finding -> "ERROR".equals(finding.severity()))
            .count();
        final int warnings = (int) model.findings().stream().filter(finding -> "WARNING".equals(finding.severity()))
            .count();
        final CodeFacts code = model.application().code();
        return new ApplicationCard.Metrics(model.types().size(), withoutRole, model.findings().size(), errors,
            warnings, model.views().useCases().size(), code == null ? null : code.files(),
            code == null ? null : code.lines(), code == null ? List.of() : code.largest().stream()
                .map(file -> new ApplicationCard.LargeType(ElementRef.type(application, file.type()), file.lines()))
                .toList());
    }

    private View.System system(final WorkspaceSnapshot snapshot) {
        final List<View.ExternalRow> callers = new ArrayList<>();
        final List<View.ExternalRow> externals = new ArrayList<>();
        final List<View.RelationRow> relations = new ArrayList<>();
        final ExportedSystem system = snapshot.system();
        if (system != null) {
            for (final ExportedSystem.Participant participant : system.participants()) {
                if (frontend(system, participant.name())) {
                    // a frontend read from its sources calls the applications
                    callers.add(new View.ExternalRow(frontendRef(participant.name()), "frontend", false));
                    continue;
                }
                if (!"external".equals(participant.type())) {
                    continue;
                }
                final ElementRef ref = new ElementRef(ElementRef.Kind.EXTERNAL, null, participant.name(),
                    participant.name());
                final boolean onlyCalls = system.interfaceRelations().stream()
                    .anyMatch(link -> link.from().equals(participant.name()))
                    && system.interfaceRelations().stream().noneMatch(link -> link.to().equals(participant.name()));
                final View.ExternalRow row = new View.ExternalRow(ref, snapshot.workspace().applications().stream()
                    .anyMatch(application -> application.name().equals(participant.name())) ? null
                        : description(snapshot, participant.name()), "planned".equals(participant.state())
                            || planned(snapshot, participant.name()));
                (onlyCalls ? callers : externals).add(row);
            }
            final Set<String> seen = new LinkedHashSet<>();
            final Map<String, SpecificationUse> uses = specificationUses(snapshot);
            for (final ExportedSystem.InterfaceLink link : system.interfaceRelations()) {
                final String via = link.interfaceType() == null ? null : ElementRef.simple(link.interfaceType());
                if (seen.add(link.from() + "|" + link.to() + "|" + via)) {
                    relations.add(new View.RelationRow(participant(snapshot, link.from()),
                        participant(snapshot, link.to()), via, link.source(), null, relationSpecification(snapshot,
                            uses, link)));
                }
            }
            // connections over channels: the contract channel by its title, linked to its page
            for (final ExportedSystem.ChannelLink link : system.channelLinks()) {
                final String via = link.channel() + (link.subscription() == null ? "" : " (" + link.subscription()
                    + ")");
                if (seen.add(link.from() + "|" + link.to() + "|" + via)) {
                    final ElementRef contract = link.contractChannel() == null ? null : system
                        .contractChannel(link.contractChannel()).map(detail -> new ElementRef(
                            ElementRef.Kind.CONTRACT_CHANNEL, null, detail.key(), title(detail)))
                        .orElse(null);
                    relations.add(new View.RelationRow(participant(snapshot, link.from()),
                        participant(snapshot, link.to()), via, link.basis(), contract));
                }
            }
        }
        final SystemGroups groups = system == null ? SystemGroups.NONE : system.groups();
        final List<View.Node> nodes = new ArrayList<>();
        callers.forEach(row -> nodes.add(systemNode(groups, row.ref(), row.description(), "CALLER")));
        cards(snapshot).forEach(card -> nodes.add(systemNode(groups, card.ref(), card.version(), "APPLICATION")));
        externals.forEach(row -> nodes.add(systemNode(groups, row.ref(), row.description(),
            row.planned() ? "PLANNED" : "EXTERNAL")));
        final Path systemDirectory = snapshot.workspace().system().output();
        return new View.System(snapshot.name(), callers, cards(snapshot), externals, relations, nodes,
            system == null ? List.of() : systemEdges(system, nodes),
            join(systemPictures(snapshot, systemDirectory), existing(snapshot, systemDirectory,
                List.of("index.html", "diagrams.md"))), specificationRows(snapshot),
            snapshot.systemOutdated().orElse(null), systemFindings(snapshot, false), systemFindings(snapshot, true),
            systemLegend(groups, nodes));
    }

    /**
     * The legend of the drawn system: the systems of its boxes in the order of their colors, and a row without color
     * for the boxes without system, if there are such boxes next to boxes with one.
     */
    private static List<View.SystemLegendRow> systemLegend(final SystemGroups groups, final List<View.Node> nodes) {
        if (groups.isEmpty()) {
            return List.of();
        }
        final List<View.SystemLegendRow> rows = new ArrayList<>(groups.systems().stream()
            .map(member -> new View.SystemLegendRow(member.system(), member.title(), member.origin().label(),
                member.color().hex())).toList());
        if (nodes.stream().anyMatch(node -> node.system() == null)) {
            rows.add(new View.SystemLegendRow(null, null, null, null));
        }
        return rows;
    }

    /**
     * The system a box of the drawn system belongs to. A frontend can be known as analysed frontend or as external
     * system of kind frontend; an external system as such.
     */
    static Optional<SystemMembership> membership(final SystemGroups groups, final ElementRef ref) {
        return switch (ref.kind()) {
            case APPLICATION -> groups.ofBox(ref.label(), false);
            case FRONTEND -> groups.of(MemberRef.frontend(ref.label()))
                .or(() -> groups.of(MemberRef.external(ref.label())));
            case EXTERNAL -> groups.of(MemberRef.external(ref.label()))
                .or(() -> groups.of(MemberRef.frontend(ref.label())));
            default -> Optional.empty();
        };
    }

    /** The findings of the system overview in its order, either those about deliveries and catalogue or the others. */
    private static List<View.SystemFindingRow> systemFindings(final WorkspaceSnapshot snapshot,
            final boolean deliveries) {
        final ExportedSystem system = snapshot.system();
        if (system == null) {
            return List.of();
        }
        return system.findings().stream().filter(finding -> DeploymentViews.aboutDeliveries(finding) == deliveries)
            .map(finding -> new View.SystemFindingRow(finding.severity(), finding.category(),
                finding.participant() == null || finding.participant().isBlank() ? null
                    : participant(snapshot, finding.participant()), finding.subject(), finding.message()))
            .toList();
    }

    private static View.Node systemNode(final SystemGroups groups, final ElementRef ref, final String note,
            final String style) {
        final Optional<SystemMembership> member = membership(groups, ref);
        return new View.Node(ref.id(), ref, ref.label(), note, null, style, member.map(SystemMembership::system)
            .orElse(null), member.map(SystemMembership::title).orElse(null), member.map(found -> found.color().hex())
                .orElse(null));
    }

    /**
     * The dependencies of the drawn system: one line from the user to the used participant, labelled with the kind of
     * the relation between the contexts (a {@code ?} marks a kind suggested by dddlens), one line from sender to
     * receiver over a channel, labelled with its contract channel, and weaker lines where a context only uses the
     * concepts of another one.
     */
    private static List<View.Edge> systemEdges(final ExportedSystem system, final List<View.Node> nodes) {
        final Set<String> ids = new LinkedHashSet<>(nodes.stream().map(View.Node::id).toList());
        final Map<String, String> kinds = new LinkedHashMap<>();
        for (final ExportedSystem.ContextLink link : system.contextRelations()) {
            kinds.put(link.downstream() + "|" + link.upstream(), contextLabel(link));
        }
        final Map<String, View.Edge> edges = new LinkedHashMap<>();
        for (final ExportedSystem.InterfaceLink link : system.interfaceRelations()) {
            final String key = link.from() + "|" + link.to();
            if (ids.contains(link.from()) && ids.contains(link.to()) && !link.from().equals(link.to())) {
                edges.putIfAbsent(key, new View.Edge(link.from(), link.to(), kinds.get(key), false));
            }
        }
        for (final ExportedSystem.ContextLink link : system.contextRelations()) {
            final String key = link.downstream() + "|" + link.upstream();
            if (ids.contains(link.downstream()) && ids.contains(link.upstream())) {
                edges.putIfAbsent(key, new View.Edge(link.downstream(), link.upstream(), kinds.get(key), false));
            }
        }
        // connections over channels run from the sender to the receiver, labelled with the contract channel
        for (final ExportedSystem.ChannelLink link : system.channelLinks()) {
            final String key = link.from() + "|" + link.to();
            if (ids.contains(link.from()) && ids.contains(link.to()) && !link.from().equals(link.to())) {
                final String label = link.contractChannel() == null ? link.channel() : system
                    .contractChannel(link.contractChannel()).map(ViewAssemblyService::title).orElse(link.channel());
                edges.merge(key, new View.Edge(link.from(), link.to(), label, false), (known, added) ->
                    known.label() != null && known.label().contains(label) ? known
                        : new View.Edge(known.from(), known.to(), known.label() == null ? label
                            : known.label() + ", " + label, false));
            }
        }
        for (final ExportedSystem.ConceptLink link : system.conceptLinks()) {
            final String key = link.from() + "|" + link.to();
            if (ids.contains(link.from()) && ids.contains(link.to())) {
                edges.putIfAbsent(key, new View.Edge(link.from(), link.to(), "CONCEPTS", true));
            }
        }
        return List.copyOf(edges.values());
    }

    private static String contextLabel(final ExportedSystem.ContextLink link) {
        if (link.kind() == null) {
            return null;
        }
        final String abbreviation = RelationKind.ofFileName(link.kind()).map(kind -> switch (kind) {
            case PARTNERSHIP -> "P";
            case SHARED_KERNEL -> "SK";
            case CUSTOMER_SUPPLIER -> "C/S";
            case CONFORMIST -> "CF";
            case ANTICORRUPTION_LAYER -> "ACL";
            case OPEN_HOST_SERVICE -> "OHS";
            case PUBLISHED_LANGUAGE -> "PL";
        }).orElse(link.kind());
        return "suggested".equals(link.kindOrigin()) ? abbreviation + "?" : abbreviation;
    }

    /** Whether the workspace marks an external system as only planned. */
    private static boolean planned(final WorkspaceSnapshot snapshot, final String name) {
        return snapshot.workspace().externalSystems().stream().anyMatch(external -> external.name().equals(name)
            && external.status() == SystemStatus.PLANNED);
    }

    private static String description(final WorkspaceSnapshot snapshot, final String name) {
        try {
            return snapshot.workspace().external(name).description();
        } catch (final RuntimeException e) {
            return null;
        }
    }

    /** Whether a participant of the system is a frontend read from its sources. */
    private static boolean frontend(final ExportedSystem system, final String name) {
        return system.frontends().stream().anyMatch(frontend -> frontend.name().equals(name) && frontend.read());
    }

    /**
     * The process map of the last run: a frame per application with its processes and the applications taking part,
     * lines for performing, calling, starting and messages.
     */
    private static View.ProcessMap processMap(final WorkspaceSnapshot snapshot) {
        final List<ProcessLink> links = snapshot.system() == null ? List.of() : snapshot.system().processLinks();
        final List<View.ProcessMapRow> rows = new ArrayList<>();
        final Map<String, View.Node> frames = new LinkedHashMap<>();
        final Map<String, View.Node> boxes = new LinkedHashMap<>();
        final List<View.Edge> edges = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        final Function<String, ElementRef> frame = name -> {
            final ElementRef ref = participant(snapshot, name);
            frames.computeIfAbsent(name, ignored -> new View.Node("app:" + name, ref, ref.label(), null, null,
                "AGGREGATE"));
            return ref;
        };
        final Function<String, String> applicationBox = name -> {
            final ElementRef ref = frame.apply(name);
            return boxes.computeIfAbsent("box:" + name, id -> new View.Node(id, ref, ref.label(), null, "app:" + name,
                "APPLICATION")).id();
        };
        for (final ProcessLink link : links) {
            frame.apply(link.application());
            final ElementRef process = processRef(link.application(), link.process(), link.name());
            boxes.put(process.application() + "#" + process.id(), new View.Node(process.application() + "#"
                + process.id(), process, link.name(), link.process(), "app:" + link.application(), link.deployed()
                    ? "ROOT" : "PLANNED"));
        }
        for (final ProcessLink link : links) {
            final String id = link.application() + "#" + link.process();
            final List<ElementRef> starts = new ArrayList<>();
            final List<String> missing = new ArrayList<>();
            for (final ProcessLink.Call call : link.calls()) {
                if (!call.known()) {
                    missing.add(call.process());
                    continue;
                }
                final ProcessLink called = links.stream().filter(other -> other.application().equals(call.application())
                    && other.process().equals(call.key())).findFirst().orElseThrow();
                starts.add(processRef(called.application(), called.process(), called.name()));
                addEdge(edges, seen, new View.Edge(id, call.application() + "#" + call.key(), "call", false));
            }
            // the systems the steps call lead from the process with the interface or channel; an application reached
            // otherwise from the code of a performer keeps the arrow from that application
            final Set<String> called = new LinkedHashSet<>();
            for (final StepCall call : link.stepCalls()) {
                called.add(call.participant());
                addEdge(edges, seen, new View.Edge(id, applicationBox.apply(call.participant()),
                    call.targetName().isEmpty() ? "calls" : call.targetName(), false));
            }
            for (final String performer : link.performers()) {
                if (!performer.equals(link.application())) {
                    addEdge(edges, seen, new View.Edge(applicationBox.apply(performer), id, "performs", false));
                }
                link.reached().stream().filter(reached -> !called.contains(reached)).forEach(reached -> addEdge(
                    edges, seen, new View.Edge(applicationBox.apply(performer), applicationBox.apply(reached),
                        "calls", false)));
            }
            final List<View.ProcessMapMessage> messages = new ArrayList<>();
            for (final ProcessLink.Message message : link.messages()) {
                final ProcessLink target = links.stream().filter(other -> other.application().equals(
                    message.application()) && other.process().equals(message.process())).findFirst().orElseThrow();
                messages.add(new View.ProcessMapMessage(message.message(), processRef(target.application(),
                    target.process(), target.name()), message.basis().label()));
                addEdge(edges, seen, new View.Edge(id, message.application() + "#" + message.process(),
                    message.message(), true));
            }
            rows.add(new View.ProcessMapRow(processRef(link.application(), link.process(), link.name()),
                link.deployed(), link.performers().stream().map(name -> participant(snapshot, name)).toList(),
                link.reached().stream().map(name -> participant(snapshot, name)).toList(), starts, missing, messages,
                link.deliveries().stream().map(delivery -> new ElementRef(ElementRef.Kind.CHART, link.application(),
                    delivery.environment(), delivery.chart() + " · " + delivery.environment())).toList()));
        }
        final List<View.Node> nodes = new ArrayList<>(frames.values());
        nodes.addAll(boxes.values());
        return new View.ProcessMap(rows, nodes, edges);
    }

    /** The other systems the steps of the processes of an application call, from the system overview. */
    private static List<StepCall> stepCalls(final WorkspaceSnapshot snapshot, final String application) {
        return snapshot.system() == null ? List.of() : snapshot.system().processLinks().stream()
            .filter(link -> link.application().equals(application)).flatMap(link -> link.stepCalls().stream())
            .toList();
    }

    private static ElementRef processRef(final String application, final String key, final String name) {
        return new ElementRef(ElementRef.Kind.PROCESS, application, key, name);
    }

    private static void addEdge(final List<View.Edge> edges, final Set<String> seen, final View.Edge edge) {
        if (seen.add(edge.from() + ">" + edge.to() + ">" + edge.label())) {
            edges.add(edge);
        }
    }

    private static ElementRef participant(final WorkspaceSnapshot snapshot, final String name) {
        if (snapshot.system() != null && frontend(snapshot.system(), name)) {
            return frontendRef(name);
        }
        return snapshot.applications().containsKey(name) ? ElementRef.application(name)
            : new ElementRef(ElementRef.Kind.EXTERNAL, null, name, name);
    }

    // ---------------------------------------------------------------------------------------------- application

    private View.Application application(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded) {
        final ApplicationCard card = card(loaded);
        final ExportedModel model = loaded.model();
        if (model == null) {
            return new View.Application(card, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), specificationsOf(snapshot, loaded.name()));
        }
        final String name = loaded.name();
        final Aggregates aggregates = aggregates(name, model);
        final List<View.UseCaseRow> useCases = model.views().useCases().stream()
            .map(useCase -> useCaseRow(index, name, model, useCase))
            .sorted(Comparator.comparing((View.UseCaseRow row) -> row.part() == null ? "" : row.part().label())
                .thenComparing(row -> row.ref().label()))
            .toList();
        final List<View.PartRow> parts = model.views().partitions().stream()
            .map(partition -> new View.PartRow(part(name, partition.name()), partition.kind(),
                partition.classification(), partition.types(), (int) useCases.stream()
                    .filter(row -> row.part() != null && row.part().id().equals(partition.name())).count()))
            .toList();
        final List<View.ModuleRow> modules = model.views().modules().stream()
            .map(module -> new View.ModuleRow(module.name(), module.analysed() ? module.layer() : null,
                module.analysed()))
            .toList();
        final List<View.TableRow> tables = tables(model).stream()
            .map(table -> new View.TableRow(new ElementRef(ElementRef.Kind.TABLE, null, table, table),
                index.reach(ElementRef.Kind.TABLE, table).size()))
            .toList();
        final List<ApplicationCard.Finding> findings = model.findings().stream()
            .map(finding -> finding(name, finding)).toList();
        final Path output = loaded.application().output().directory();
        return new View.Application(card, aggregates.rows(), aggregates.nodes(), aggregates.edges(), parts, modules,
            useCases, index.interfaces(name), tables, findings,
            join(pictures(snapshot, loaded, diagram -> OVERVIEWS.contains(diagram.kind())),
                existing(snapshot, output, outputFiles(output))),
            specificationsOf(snapshot, name));
    }

    /** The aggregates of an application as a list and as a drawing. */
    private record Aggregates(List<View.AggregateRow> rows, List<View.Node> nodes, List<View.Edge> edges) {
    }

    /**
     * Collects the aggregates: each root with the types reached from it by containment or identity, without
     * crossing into another aggregate; the repository managing it; the use cases changing or only reading it. The
     * drawing has one group per aggregate, so that a type shared by two aggregates appears in both, and dashed lines
     * where a type refers to another aggregate by its identity.
     */
    private static Aggregates aggregates(final String application, final ExportedModel model) {
        final List<ExportedType> roots = model.types().stream().filter(type -> hasRole(type, "AGGREGATE_ROOT"))
            .sorted(Comparator.comparing(type -> ElementRef.simple(type.name()))).toList();
        final Set<String> rootNames = new LinkedHashSet<>(roots.stream().map(ExportedType::name).toList());
        final List<View.AggregateRow> rows = new ArrayList<>();
        final List<View.Node> nodes = new ArrayList<>();
        final List<View.Edge> edges = new ArrayList<>();
        for (final ExportedType root : roots) {
            final String group = "aggregate:" + root.name();
            nodes.add(new View.Node(group, ElementRef.type(application, root.name()), ElementRef.simple(root.name()),
                "AGGREGATE", null, "AGGREGATE"));
            nodes.add(new View.Node(memberId(root.name(), root.name()), ElementRef.type(application, root.name()),
                ElementRef.simple(root.name()), roleText(root), group, "ROOT"));
            final List<View.AggregateMember> members = new ArrayList<>();
            final Set<String> reached = new LinkedHashSet<>(List.of(root.name()));
            final List<String> open = new ArrayList<>(List.of(root.name()));
            while (!open.isEmpty()) {
                final String holder = open.removeFirst();
                for (final ExportedRelation relation : model.relations()) {
                    if (!relation.from().equals(holder) || !MEMBER_RELATIONS.contains(relation.kind())
                        || rootNames.contains(relation.to()) || !reached.add(relation.to())) {
                        continue;
                    }
                    final Optional<ExportedType> member = model.type(relation.to());
                    if (member.isEmpty()) {
                        continue;
                    }
                    open.add(relation.to());
                    members.add(new View.AggregateMember(ElementRef.type(application, relation.to()),
                        member.get().roles().isEmpty() ? null : member.get().roles().getFirst().role(),
                        relation.kind(), ElementRef.type(application, holder)));
                    nodes.add(new View.Node(memberId(root.name(), relation.to()),
                        ElementRef.type(application, relation.to()), ElementRef.simple(relation.to()),
                        roleText(member.get()), group, "TYPE"));
                    edges.add(new View.Edge(memberId(root.name(), holder), memberId(root.name(), relation.to()),
                        relation.label(), false));
                }
            }
            for (final ExportedRelation relation : model.relations()) {
                if ("REFERENCES_BY_ID".equals(relation.kind()) && reached.contains(relation.from())
                    && rootNames.contains(relation.to()) && !relation.to().equals(root.name())) {
                    edges.add(new View.Edge(memberId(root.name(), relation.from()),
                        memberId(relation.to(), relation.to()), relation.label(), true));
                }
            }
            final String repository = model.relations().stream()
                .filter(relation -> "MANAGES".equals(relation.kind()) && relation.to().equals(root.name()))
                .map(ExportedRelation::from).findFirst().orElse(null);
            int writing = 0;
            int reading = 0;
            for (final ExportedViews.UseCase useCase : model.views().useCases()) {
                final Set<String> access = new LinkedHashSet<>(useCase.aggregates().stream()
                    .filter(candidate -> candidate.aggregate().equals(root.name()))
                    .map(ExportedViews.AggregateAccess::access).toList());
                if (access.contains("WRITE")) {
                    writing++;
                } else if (!access.isEmpty()) {
                    reading++;
                }
            }
            final String part = model.views().partOf(root.name());
            rows.add(new View.AggregateRow(ElementRef.type(application, root.name()),
                part == null ? null : part(application, part),
                repository == null ? null : ElementRef.type(application, repository), writing, reading, members));
        }
        return new Aggregates(rows, nodes, edges.stream().distinct().toList());
    }

    private static String memberId(final String root, final String type) {
        return "aggregate:" + root + ":" + type;
    }

    private static View.UseCaseRow useCaseRow(final WorkspaceIndex index, final String application,
            final ExportedModel model, final ExportedViews.UseCase useCase) {
        final List<String> callers = new ArrayList<>(useCase.operations());
        index.startedBy(application, useCase.entry()).stream().map(ElementRef::application).distinct()
            .forEach(callers::add);
        final String part = partOf(model, useCase);
        return new View.UseCaseRow(ElementRef.useCase(application, useCase.entry()),
            part == null ? null : part(application, part), useCase.kind(), callers, useCase.openEnds().size());
    }

    private static String partOf(final ExportedModel model, final ExportedViews.UseCase useCase) {
        final String own = model.views().partOf(useCase.entry());
        if (own != null) {
            return own;
        }
        return useCase.participants().stream().map(ExportedViews.Participant::part).filter(Objects::nonNull)
            .findFirst().orElse(null);
    }

    private static Set<String> tables(final ExportedModel model) {
        final Set<String> tables = new TreeSet<>();
        if (model.edges() != null) {
            model.edges().persistenceTypes().stream().map(ExportedEdges.PersistenceType::table)
                .filter(Objects::nonNull).forEach(tables::add);
        }
        model.views().useCases().forEach(useCase -> useCase.endpoints().stream()
            .filter(endpoint -> "TABLE".equals(endpoint.kind())).forEach(endpoint -> tables.add(endpoint.name())));
        return tables;
    }

    private static ApplicationCard.Finding finding(final String application, final ExportedFinding finding) {
        return new ApplicationCard.Finding(finding.code(), finding.severity(), finding.message(),
            finding.type() == null ? null : ElementRef.type(application, finding.type()));
    }

    private static ElementRef part(final String application, final String name) {
        return new ElementRef(ElementRef.Kind.PART, application, name, name);
    }

    // ---------------------------------------------------------------------------------------------- types

    private View.Types types(final WorkspaceSnapshot snapshot, final LoadedApplication loaded,
            final ViewQuery.Types query) {
        final ExportedModel model = loaded.model();
        final List<View.TypeRow> all = model.types().stream().map(type -> new View.TypeRow(
            ElementRef.type(loaded.name(), type.name()), type.roles().stream().map(ExportedRole::role).toList(),
            type.roles().isEmpty() ? null : type.roles().getFirst().sourceKind(), type.layer(), type.module(),
            model.views().partOf(type.name()))).toList();
        final String text = blank(query.text()) ? null : query.text().trim().toLowerCase(Locale.ROOT);
        final List<View.TypeRow> rows = all.stream()
            .filter(row -> text == null || row.ref().label().toLowerCase(Locale.ROOT).contains(text))
            .filter(row -> blank(query.role()) || row.roles().contains(query.role()))
            .filter(row -> blank(query.source()) || query.source().equals(row.source()))
            .filter(row -> blank(query.layer()) || query.layer().equals(row.layer()))
            .filter(row -> blank(query.part()) || query.part().equals(row.part()))
            .filter(row -> !query.withoutRole() || row.roles().isEmpty())
            .sorted(Comparator.comparing((View.TypeRow row) -> row.ref().label()).thenComparing(row -> row.ref().id()))
            .toList();
        return new View.Types(ElementRef.application(loaded.name()), all.size(), rows,
            distinct(all.stream().flatMap(row -> row.roles().stream())),
            distinct(all.stream().map(View.TypeRow::source)), distinct(all.stream().map(View.TypeRow::layer)),
            distinct(all.stream().map(View.TypeRow::part)));
    }

    private static List<String> distinct(final Stream<String> values) {
        return values.filter(Objects::nonNull).collect(java.util.stream.Collectors.toCollection(TreeSet::new))
            .stream().toList();
    }

    private static boolean blank(final String value) {
        return value == null || value.isBlank();
    }

    // ---------------------------------------------------------------------------------------------- part

    private View.Part part(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded, final String name) {
        final ExportedModel model = loaded.model();
        final String application = loaded.name();
        final ExportedViews.Partition partition = model.views().partitions().stream()
            .filter(candidate -> candidate.name().equals(name)).findFirst()
            .orElseThrow(() -> unknown("part " + name + " of " + application));
        final List<ExportedType> members = model.types().stream()
            .filter(type -> name.equals(model.views().partOf(type.name()))).toList();
        final Set<String> memberNames = new LinkedHashSet<>(members.stream().map(ExportedType::name).toList());
        final List<View.Node> nodes = new ArrayList<>();
        final List<View.Edge> edges = new ArrayList<>();
        final Set<String> placed = new LinkedHashSet<>();
        final boolean detailed = members.size() <= PART_DETAIL_LIMIT;
        for (final ExportedType root : members.stream().filter(type -> hasRole(type, "AGGREGATE_ROOT")).toList()) {
            final String group = "aggregate:" + root.name();
            nodes.add(new View.Node(group, ElementRef.type(application, root.name()), ElementRef.simple(root.name()),
                "AGGREGATE", null, "AGGREGATE"));
            nodes.add(node(application, root, group, "ROOT"));
            placed.add(root.name());
            if (detailed) {
                for (final ExportedRelation relation : model.relations()) {
                    if (relation.from().equals(root.name()) && MEMBER_RELATIONS.contains(relation.kind())
                        && memberNames.contains(relation.to()) && placed.add(relation.to())) {
                        model.type(relation.to()).ifPresent(member -> nodes.add(node(application, member, group,
                            "TYPE")));
                        edges.add(new View.Edge(root.name(), relation.to(), relation.label(), false));
                    }
                }
            }
        }
        for (final ExportedType member : members) {
            if (placed.contains(member.name())) {
                continue;
            }
            final boolean port = hasRole(member, "SECONDARY_PORT") || hasRole(member, "REPOSITORY");
            final boolean adapter = hasRole(member, "SECONDARY_ADAPTER");
            if (detailed || port) {
                nodes.add(node(application, member, null, port ? "PORT" : adapter ? "ADAPTER" : "TYPE"));
                placed.add(member.name());
            }
        }
        final List<View.UseCaseRow> useCases = new ArrayList<>();
        for (final ExportedViews.UseCase useCase : model.views().useCases()) {
            if (!name.equals(partOf(model, useCase)) && useCase.participants().stream()
                .noneMatch(participant -> name.equals(participant.part()))) {
                continue;
            }
            useCases.add(useCaseRow(index, application, model, useCase));
            final String id = "use-case:" + useCase.entry();
            nodes.add(new View.Node(id, ElementRef.useCase(application, useCase.entry()),
                ElementRef.useCaseLabel(useCase.entry()), useCase.kind(), null, "USE_CASE"));
            final Set<String> linked = new LinkedHashSet<>();
            for (final ExportedViews.AggregateAccess access : useCase.aggregates()) {
                if (placed.contains(access.aggregate()) && linked.add(access.aggregate())) {
                    edges.add(new View.Edge(id, access.aggregate(), access.access(), false));
                }
            }
            for (final ExportedViews.Participant participant : useCase.participants()) {
                if (placed.contains(participant.type()) && linked.add(participant.type())) {
                    edges.add(new View.Edge(id, participant.type(), null, false));
                }
            }
        }
        for (final ExportedRelation relation : model.relations()) {
            if (placed.contains(relation.from()) && placed.contains(relation.to())
                && !MEMBER_RELATIONS.contains(relation.kind()) && !relation.from().equals(relation.to())) {
                edges.add(new View.Edge(relation.from(), relation.to(), null, true));
            }
        }
        final List<View.PartUse> uses = partition.uses().stream()
            .map(use -> new View.PartUse(part(application, use.upstream()), use.kind(), use.evidence())).toList();
        final List<View.PartUse> usedBy = model.views().partitions().stream()
            .flatMap(other -> other.uses().stream().filter(use -> use.upstream().equals(name))
                .map(use -> new View.PartUse(part(application, other.name()), use.kind(), use.evidence())))
            .toList();
        final List<View.Node> distinctNodes = nodes.stream().collect(java.util.stream.Collectors.toMap(
            View.Node::id, node -> node, (first, second) -> first, LinkedHashMap::new)).values().stream().toList();
        return new View.Part(part(application, name), partition.kind(), partition.classification(),
            partition.description(), distinctNodes, edges.stream().distinct().toList(), uses, usedBy,
            useCases.stream().sorted(Comparator.comparing(row -> row.ref().label())).toList(),
            // without aggregates the part has no diagram of its own: the areas whose root lies in it stand for it,
            // with the overview of all areas
            pictures(snapshot, loaded, diagram -> "DOMAIN_PARTITION".equals(diagram.kind())
                && name.equals(diagram.subject()) || "DOMAIN_AREA".equals(diagram.kind())
                    && memberNames.contains(diagram.subject()) || "DOMAIN_AREAS".equals(diagram.kind())));
    }

    private static View.Node node(final String application, final ExportedType type, final String group,
            final String style) {
        return new View.Node(type.name(), ElementRef.type(application, type.name()), ElementRef.simple(type.name()),
            roleText(type), group, style);
    }

    private static String roleText(final ExportedType type) {
        return type.roles().isEmpty() ? "ohne Rolle" : type.roles().getFirst().role();
    }

    private static boolean hasRole(final ExportedType type, final String role) {
        return type.roles().stream().anyMatch(candidate -> candidate.role().equals(role));
    }

    // ---------------------------------------------------------------------------------------------- use case

    private View.UseCase useCase(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded, final String entry) {
        final String application = loaded.name();
        final ExportedModel model = loaded.model();
        final ExportedViews.UseCase useCase = index.useCases(application).get(entry);
        if (useCase == null) {
            throw unknown("use case " + entry + " of " + application);
        }
        final Set<String> open = new LinkedHashSet<>(useCase.openEnds().stream().map(ExportedViews.OpenEnd::at)
            .toList());
        final Map<String, List<View.Box>> columns = new LinkedHashMap<>();
        List.of("CALLERS", "ENTRY", "APPLICATION", "DOMAIN", "EXIT", "TARGETS")
            .forEach(key -> columns.put(key, new ArrayList<>()));
        for (final ElementRef caller : index.startedBy(application, entry)) {
            columns.get("CALLERS").add(new View.Box(caller, caller.application() + " · " + caller.label(), null,
                false));
        }
        useCase.operations().forEach(operation -> columns.get("CALLERS").add(new View.Box(null, operation, "HTTP",
            false)));
        for (final ExportedViews.Participant participant : useCase.participants()) {
            final String column = switch (participant.layer()) {
                case "INBOUND_ADAPTER", "INBOUND_PORT" -> "ENTRY";
                case "APPLICATION" -> "APPLICATION";
                case "DOMAIN" -> "DOMAIN";
                default -> "EXIT";
            };
            final ExportedType type = model.type(participant.type()).orElse(null);
            columns.get(column).add(new View.Box(ElementRef.type(application, participant.type()),
                ElementRef.simple(participant.type()), type == null ? participant.layer() : roleText(type),
                open.contains(participant.type())));
        }
        for (final String at : open) {
            if (useCase.participants().stream().noneMatch(participant -> participant.type().equals(at))) {
                columns.get("APPLICATION").add(new View.Box(ElementRef.type(application, at), ElementRef.simple(at),
                    "ohne Rolle", true));
            }
        }
        // the boxes by the names the edges use: types by their name, endpoints as KIND:name
        final Map<String, ElementRef> boxes = new LinkedHashMap<>();
        columns.values().forEach(column -> column.stream().map(View.Box::ref).filter(Objects::nonNull)
            .filter(ref -> ref.kind() == ElementRef.Kind.TYPE).forEach(ref -> boxes.putIfAbsent(ref.id(), ref)));
        for (final ExportedViews.Endpoint endpoint : useCase.endpoints()) {
            final ElementRef target = WorkspaceIndex.target(endpoint);
            columns.get("TARGETS").add(new View.Box(target, "CHANNEL".equals(endpoint.kind())
                ? channelLabel(snapshot, application, endpoint.name()) : target.label(), endpoint.access(), false,
                endpoint.configured()));
            boxes.putIfAbsent(endpoint.kind() + ":" + endpoint.name(), target);
        }
        final List<View.Link> links = useCase.edges().stream()
            .filter(edge -> boxes.containsKey(edge.from()) && boxes.containsKey(edge.to())
                && !edge.from().equals(edge.to()))
            .map(edge -> new View.Link(boxes.get(edge.from()), boxes.get(edge.to()), edge.viaInterface()))
            .distinct().toList();
        final List<View.UseCaseCall> calls = useCase.steps().stream()
            .filter(step -> boxes.containsKey(step.from()) && boxes.containsKey(step.to()))
            .map(step -> new View.UseCaseCall(boxes.get(step.from()), step.method(), boxes.get(step.to()),
                step.called(), step.line()))
            .toList();
        final String part = partOf(model, useCase);
        final String simple = ElementRef.simple(entry);
        return new View.UseCase(ElementRef.useCase(application, entry), part == null ? null
            : part(application, part), useCase.kind(), useCase.input() == null ? null
                : ElementRef.type(application, useCase.input()),
            columns.entrySet().stream().map(column -> new View.Column(column.getKey(), column.getValue())).toList(),
            useCase.openEnds().stream().map(end -> new View.OpenEnd(ElementRef.type(application, end.at()),
                end.reason())).toList(),
            useCase.continuations().stream().map(continuation -> new View.Continuation(
                ElementRef.application(continuation.application()), continuation.via(), continuation.certainty(),
                continuation.useCases().stream().map(started -> ElementRef.useCase(continuation.application(),
                    started)).toList())).toList(),
            index.startedBy(application, entry),
            pictures(snapshot, loaded, diagram -> ("USE_CASE".equals(diagram.kind())
                || "SEQUENCE".equals(diagram.kind())) && entry.equals(diagram.subject())
                || callerWithoutInterface(diagram, useCase)), links, calls, ways(loaded, entry));
    }

    // ---------------------------------------------------------------------------------------------- type

    private View.Type type(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded, final String name) {
        final String application = loaded.name();
        final ExportedModel model = loaded.model();
        final ExportedType type = model.type(name).or(() -> adapterOutsideScope(model, name))
            .orElseThrow(() -> unknown("type " + name + " of " + application));
        final List<View.RoleRow> roles = type.roles().stream().map(role -> new View.RoleRow(role.family(),
            role.role(), role.sourceKind(), role.sourceRef(), role.details(), role.overruled())).toList();
        final boolean editable = type.roles().stream().noneMatch(role -> CODE_SOURCES.contains(role.sourceKind()));
        final String part = model.views().partOf(name);
        final List<View.RelationOfType> relations = new ArrayList<>();
        for (final ExportedRelation relation : model.relations()) {
            if (relation.from().equals(name) && !relation.to().equals(name)) {
                relations.add(new View.RelationOfType(relation.kind(), relation.label(),
                    ElementRef.type(application, relation.to()), true));
            } else if (relation.to().equals(name) && !relation.from().equals(name)) {
                relations.add(new View.RelationOfType(relation.kind(), relation.label(),
                    ElementRef.type(application, relation.from()), false));
            }
        }
        final List<ApplicationCard.Finding> findings = model.findings().stream()
            .filter(finding -> name.equals(finding.type())).map(finding -> finding(application, finding)).toList();
        return new View.Type(ElementRef.type(application, name), type.kind(), roles, editable, type.layer(),
            type.module(), part == null ? null : part(application, part),
            part == null ? null : model.views().partBasisOf(name), index.occurrences(application, name),
            relations, findings, source(snapshot, loaded, name),
            pictures(snapshot, loaded, diagram -> TYPE_DIAGRAMS.contains(diagram.kind())
                && (diagram.about(name) || diagram.implementing(name))));
    }

    /**
     * An adapter outside the scope of the analysis has no roles, but the views of use cases, interfaces and process
     * steps name it; its page shows the source and the relations it has.
     */
    private static Optional<ExportedType> adapterOutsideScope(final ExportedModel model, final String name) {
        final ExportedEdges edges = model.edgesOrEmpty();
        final boolean adapter = edges.inbound().stream().anyMatch(inbound -> inbound.type().equals(name))
            || edges.outbound().stream().anyMatch(outbound -> outbound.type().equals(name)
                || outbound.clients().stream().anyMatch(client -> client.type().equals(name)));
        return adapter ? Optional.of(new ExportedType(name, "CLASS", List.of(), null, null, null)) : Optional.empty();
    }

    /**
     * Tells where the source of a type is.
     *
     * @param snapshot the read workspace
     * @param loaded   the application
     * @param type     qualified name
     * @return the information for the view
     */
    View.SourceInfo source(final WorkspaceSnapshot snapshot, final LoadedApplication loaded, final String type) {
        final List<Path> folders = snapshot.workspace().sourceDirectories(loaded.application());
        if (folders.isEmpty()) {
            return new View.SourceInfo(false, null, "NO_PROJECT");
        }
        return folders.stream().map(folder -> sources.locate(folder, type)).flatMap(Optional::stream).findFirst()
            .map(file -> new View.SourceInfo(true, file.toString(), null))
            .orElseGet(() -> new View.SourceInfo(false, null, "NOT_FOUND"));
    }

    // ---------------------------------------------------------------------------------------------- reach, interface

    private static View.Reach reach(final WorkspaceIndex index, final ViewQuery.Reach query) {
        final ElementRef target = index.target(query.kind(), query.name())
            .orElseGet(() -> new ElementRef(query.kind(), null, query.name(), query.name()));
        return new View.Reach(target, index.reach(query.kind(), query.name()));
    }

    /**
     * The diagram of an inbound adapter that offers no interface of its own, e.g. a controller without generated
     * interface, belongs to the use cases it calls: there is no other element of the model to show it at.
     */
    private static boolean callerWithoutInterface(final ExportedViews.Diagram diagram,
            final ExportedViews.UseCase useCase) {
        return "ADAPTER_IN_DETAIL".equals(diagram.kind()) && diagram.implemented().isEmpty()
            && useCase.participants().stream().anyMatch(participant -> "CALLER".equals(participant.reach())
                && diagram.about(participant.type()));
    }

    private View.Interface anInterface(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final LoadedApplication loaded, final String name) {
        final String application = loaded.name();
        final ExportedModel model = loaded.model();
        final View.InterfaceRow row = index.interfaces(application).stream()
            .filter(candidate -> candidate.ref().id().equals(name)).findFirst()
            .orElseThrow(() -> unknown("interface " + name + " of " + application));
        final ExportedEdges edges = model.edges() == null ? ExportedEdges.EMPTY : model.edges();
        final List<View.Operation> operations = new ArrayList<>();
        if (row.offered()) {
            edges.inbound().stream().flatMap(inbound -> inbound.apis().stream())
                .filter(api -> api.type().equals(name)).findFirst()
                .ifPresent(api -> api.operations().forEach(operation -> operations.add(new View.Operation(
                    operation.name(), operation.httpMethod(), operation.httpPath(),
                    startedUseCase(index, application, operation.name(), operation.httpMethod(),
                        operation.httpPath())))));
            return new View.Interface(row.ref(), true, operations, index.callers(application, name), null,
                pictures(snapshot, loaded, diagram -> "ADAPTER_IN_DETAIL".equals(diagram.kind())
                    && diagram.implementing(name)), interfaceSpecifications(snapshot, application, name, true));
        }
        edges.outbound().stream().flatMap(outbound -> outbound.clients().stream())
            .filter(client -> client.type().equals(name)).findFirst()
            .ifPresent(client -> client.operations().forEach(operation -> operations.add(new View.Operation(
                operation.name(), operation.httpMethod(), operation.httpPath(), row.other() == null
                    || row.other().kind() != ElementRef.Kind.APPLICATION ? null : startedUseCase(index,
                        row.other().id(), operation.name(), operation.httpMethod(), operation.httpPath())))));
        return new View.Interface(row.ref(), false, operations, List.of(), row.other(), List.of(),
            interfaceSpecifications(snapshot, application, name, false));
    }

    /**
     * The specifications whose operations an interface carries out, or that a client calls.
     *
     * @param snapshot    the open workspace
     * @param application the application
     * @param type        the qualified name of the interface or client
     * @param offered     whether it is offered
     * @return the specifications, each once
     */
    private static List<ElementRef> interfaceSpecifications(final WorkspaceSnapshot snapshot,
            final String application, final String type, final boolean offered) {
        if (snapshot.system() == null) {
            return List.of();
        }
        final Map<String, SpecificationUse> uses = specificationUses(snapshot);
        final SpecificationKeys keys = keys(snapshot);
        return snapshot.system().apiContracts().stream().filter(contract -> offered
            ? contract.provider(application).stream().flatMap(provider -> provider.operations().stream())
                .anyMatch(operation -> operation.endpoint() != null && operation.endpoint().type().equals(type))
            : contract.users().stream().anyMatch(user -> user.participant().equals(application)
                && user.via() instanceof UseVia.Client client && client.client().qualifiedName().equals(type)))
            .map(contract -> specificationRef(uses.get(keys.key(contract)))).distinct().toList();
    }

    /**
     * Finds the use case an operation starts: the use case whose callers name the operation, by its HTTP method and
     * path or by its name.
     */
    private static ElementRef startedUseCase(final WorkspaceIndex index, final String application,
            final String name, final String method, final String path) {
        final String http = method == null || path == null ? null : method + " " + path;
        return index.useCases(application).values().stream()
            .filter(useCase -> http != null && useCase.operations().contains(http)
                || name != null && useCase.operations().contains(name))
            .findFirst().map(useCase -> ElementRef.useCase(application, useCase.entry())).orElse(null);
    }

    // ---------------------------------------------------------------------------------------------- frontends

    private static AnalysedFrontend frontendOf(final WorkspaceSnapshot snapshot, final String name) {
        return (snapshot.system() == null ? List.<AnalysedFrontend>of() : snapshot.system().frontends()).stream()
            .filter(frontend -> frontend.name().equals(name) && frontend.read()).findFirst()
            .orElseThrow(() -> unknown("frontend " + name));
    }

    private View.Frontend frontend(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final String name) {
        final AnalysedFrontend frontend = frontendOf(snapshot, name);
        final FrontendApplication read = frontend.frontend();
        final FrontendReach reach = new FrontendReach();
        final List<View.RouteRow> routes = new ArrayList<>();
        for (final Route top : read.routes()) {
            routeRows(frontend, reach, top, 0, routes);
        }
        final List<ElementRef> specifications = new ArrayList<>();
        final SpecificationKeys keys = keys(snapshot);
        frontend.specifications().forEach((application, specs) -> specs.forEach(spec -> specifications.add(
            new ElementRef(ElementRef.Kind.SPECIFICATION, application, keys.key(spec), keys.key(spec)))));
        final List<View.OperationRow> operations = frontend.match().operations().stream()
            .map(target -> operationRow(snapshot, index, target.application(), target.operation(),
                target.endpoint(), target.callers().size())).toList();
        final Path directory = snapshot.workspace().system().output();
        final Drawing drawing = frontendDrawing(snapshot, frontend);
        return new View.Frontend(frontendRef(name), read.framework(), routes, specifications, operations,
            findings(frontend.match().findings()), read.missingPackages(), frontend.problems(),
            join(pictures(snapshot, directory, "frontend-" + fileName(name), name),
                existing(snapshot, directory, List.of("index.html"))),
            snapshot.workspace().frontends().stream().filter(entry -> entry.name().equals(name)).findFirst()
                .map(entry -> entry.prefixes()).orElse(List.of()),
            snapshot.workspace().applications().stream().map(application -> application.name()).toList(),
            drawing.nodes(), drawing.edges(), snapshot.system() == null ? null
                : membership(snapshot.system().groups(), frontendRef(name)).map(member -> new View.SystemLegendRow(
                    member.system(), member.title(), member.origin().label(), member.color().hex())).orElse(null));
    }

    /**
     * A drawing of a frontend or of one of its routes: boxes and lines for the interactive drawing of the web UI.
     *
     * @param nodes the boxes
     * @param edges the lines
     */
    private record Drawing(List<View.Node> nodes, List<View.Edge> edges) {
    }

    /** The frontend drawn: its routes and the services they reach in one group, the backends the services call. */
    private static Drawing frontendDrawing(final WorkspaceSnapshot snapshot, final AnalysedFrontend frontend) {
        final FrontendApplication read = frontend.frontend();
        final FrontendReach reach = new FrontendReach();
        final String group = "frontend";
        final Map<String, View.Node> nodes = new LinkedHashMap<>();
        final Map<String, View.Edge> edges = new LinkedHashMap<>();
        nodes.put(group, new View.Node(group, frontendRef(frontend.name()), frontend.name(), "Frontend", null,
            "AGGREGATE"));
        for (final Route route : read.allRoutes()) {
            if (route.component() == null) {
                continue;
            }
            final String id = "route:" + route.id();
            nodes.putIfAbsent(id, new View.Node(id, routeRef(frontend.name(), route), "/" + route.path(),
                route.component(), group, "USE_CASE"));
            reach.reach(read, route).calls().stream().filter(call -> !call.generated()).map(ApiCall::owner)
                .distinct().forEach(owner -> {
                    nodes.putIfAbsent("service:" + owner, new View.Node("service:" + owner,
                        elementRef(frontend, owner), owner, null, group, "PORT"));
                    edges.putIfAbsent(id + "|" + owner, new View.Edge(id, "service:" + owner, null, false));
                });
        }
        backendEdges(snapshot, frontend, read.calls(), nodes, edges);
        return new Drawing(List.copyOf(nodes.values()), List.copyOf(edges.values()));
    }

    /** The route drawn: the route, its own components and services in one group, the backends the services call. */
    private static Drawing routeDrawing(final WorkspaceSnapshot snapshot, final AnalysedFrontend frontend,
            final Route route, final FrontendReach.Reached reached) {
        final FrontendApplication read = frontend.frontend();
        final String group = "frontend";
        final Map<String, View.Node> nodes = new LinkedHashMap<>();
        final Map<String, View.Edge> edges = new LinkedHashMap<>();
        nodes.put(group, new View.Node(group, frontendRef(frontend.name()), frontend.name(), "Frontend", null,
            "AGGREGATE"));
        final String routeId = "route:" + route.id();
        nodes.put(routeId, new View.Node(routeId, routeRef(frontend.name(), route), "/" + route.path(), null,
            group, "USE_CASE"));
        final Set<String> own = new LinkedHashSet<>();
        reached.components().forEach(name -> read.component(name).filter(component -> !component.external())
            .ifPresent(component -> own.add(component.name())));
        own.forEach(name -> nodes.put("component:" + name, new View.Node("component:" + name,
            elementRef(frontend, name), name, null, group, "TYPE")));
        if (route.component() != null && own.contains(route.component())) {
            edges.put(routeId + "|" + route.component(), new View.Edge(routeId, "component:" + route.component(),
                null, false));
        }
        final List<ApiCall> calls = reached.calls().stream().filter(call -> !call.generated()).toList();
        final Set<String> owners = new LinkedHashSet<>();
        calls.forEach(call -> owners.add(call.owner()));
        owners.forEach(owner -> nodes.putIfAbsent("service:" + owner, new View.Node("service:" + owner,
            elementRef(frontend, owner), owner, null, group, "PORT")));
        for (final String name : own) {
            final FrontendComponent component = read.component(name).orElseThrow();
            component.children().stream().filter(own::contains).filter(child -> !child.equals(name)).distinct()
                .forEach(child -> edges.putIfAbsent(name + "|" + child, new View.Edge("component:" + name,
                    "component:" + child, null, true)));
            component.calls().stream().map(call -> call.contains(".") ? call.substring(0, call.indexOf('.')) : call)
                .filter(owners::contains).distinct().forEach(owner -> edges.putIfAbsent(name + "|" + owner,
                    new View.Edge("component:" + name, "service:" + owner, null, false)));
        }
        backendEdges(snapshot, frontend, calls, nodes, edges);
        return new Drawing(List.copyOf(nodes.values()), List.copyOf(edges.values()));
    }

    /** Per service and backend a line labelled with the number of operations the service uses there. */
    private static void backendEdges(final WorkspaceSnapshot snapshot, final AnalysedFrontend frontend,
            final List<ApiCall> calls, final Map<String, View.Node> nodes, final Map<String, View.Edge> edges) {
        final Map<String, Map<String, Set<String>>> used = new LinkedHashMap<>();
        for (final ApiMatch.CallTarget target : frontend.match().calls()) {
            if (target.application() != null && target.operation() != null && !target.call().generated()
                && calls.contains(target.call())) {
                used.computeIfAbsent(target.call().owner(), owner -> new LinkedHashMap<>())
                    .computeIfAbsent(target.application(), application -> new LinkedHashSet<>())
                    .add(target.operation().id());
            }
        }
        used.forEach((owner, perBackend) -> perBackend.forEach((application, operations) -> {
            nodes.putIfAbsent("service:" + owner, new View.Node("service:" + owner, elementRef(frontend, owner),
                owner, null, "frontend", "PORT"));
            nodes.putIfAbsent("backend:" + application, new View.Node("backend:" + application,
                snapshot.applications().containsKey(application) ? ElementRef.application(application)
                    : new ElementRef(ElementRef.Kind.EXTERNAL, null, application, application), application,
                null, null, "NEIGHBOUR"));
            edges.putIfAbsent(owner + "|" + application, new View.Edge("service:" + owner,
                "backend:" + application, String.valueOf(operations.size()), false));
        }));
    }

    private static void routeRows(final AnalysedFrontend frontend, final FrontendReach reach, final Route route,
            final int depth, final List<View.RouteRow> rows) {
        final List<ApiCall> calls = reach.reach(frontend.frontend(), route).calls().stream()
            .filter(call -> !call.generated()).toList();
        final Set<String> places = new LinkedHashSet<>();
        calls.forEach(call -> places.add(call.source().toString()));
        final int findings = (int) frontend.match().findings().stream()
            .filter(finding -> places.contains(finding.element())).count();
        rows.add(new View.RouteRow(routeRef(frontend.name(), route), depth, route.component(), route.redirect(),
            route.lazy(), calls.size(), findings));
        route.children().forEach(child -> routeRows(frontend, reach, child, depth + 1, rows));
    }

    private View.Route route(final WorkspaceSnapshot snapshot, final WorkspaceIndex index, final String name,
            final String id) {
        final AnalysedFrontend frontend = frontendOf(snapshot, name);
        final FrontendApplication read = frontend.frontend();
        // the web UI sends the empty route as "-", since the address of a view cannot end with a single slash
        final String wanted = EMPTY_ROUTE.equals(id) ? "/" : id;
        final Route route = read.allRoutes().stream().filter(candidate -> candidate.id().equals(wanted))
            .sorted(Comparator.comparing(candidate -> candidate.component() == null)).findFirst()
            .orElseThrow(() -> unknown("route " + id + " of " + name));
        final FrontendReach.Reached reached = new FrontendReach().reach(read, route);
        final List<String> components = reached.components().stream().map(component -> read.component(component)
            .filter(FrontendComponent::external).map(found -> component + " (external)").orElse(component))
            .toList();
        final List<ApiCall> calls = reached.calls().stream().filter(call -> !call.generated()).toList();
        final List<String> services = calls.stream().map(ApiCall::owner).distinct().toList();
        final Map<String, View.OperationRow> operations = new LinkedHashMap<>();
        final List<View.CallRow> rows = callRows(snapshot, index, frontend, calls, operations);
        final Set<String> places = new LinkedHashSet<>();
        calls.forEach(call -> places.add(call.source().toString()));
        final Path directory = snapshot.workspace().system().output();
        final Drawing drawing = routeDrawing(snapshot, frontend, route, reached);
        return new View.Route(routeRef(name, route), frontendRef(name), route.component(), components, services,
            rows, List.copyOf(operations.values()), findings(frontend.match().findings().stream()
                .filter(finding -> places.contains(finding.element())).toList()),
            pictures(snapshot, directory, "route-" + fileName(name) + "-" + fileName(route.id()),
                name + " /" + route.path()), drawing.nodes(), drawing.edges());
    }

    private View.OperationDetail operation(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final String id) {
        for (final AnalysedFrontend frontend : snapshot.system() == null ? List.<AnalysedFrontend>of()
            : snapshot.system().frontends()) {
            if (!frontend.read()) {
                continue;
            }
            for (final ApiMatch.OperationTarget target : frontend.match().operations()) {
                if (!operationId(target.operation()).equals(id)) {
                    continue;
                }
                final View.OperationRow row = operationRow(snapshot, index, target.application(),
                    target.operation(), target.endpoint(), target.callers().size());
                final FrontendReach reach = new FrontendReach();
                final List<ElementRef> routes = frontend.frontend().allRoutes().stream()
                    .filter(route -> reach.reach(frontend.frontend(), route).calls().stream()
                        .anyMatch(target.callers()::contains))
                    .map(route -> routeRef(frontend.name(), route)).distinct().toList();
                return new View.OperationDetail(row.ref(), row, target.operation().specification(),
                    target.callers().stream().map(call -> new View.CallRow(call.owner(), call.member(), call.verb(),
                        call.path(), call.source().toString(), row.ref())).toList(), routes,
                    frontendRef(frontend.name()));
            }
        }
        // an operation of a contract no frontend calls: its endpoint at the first provider that carries it out
        for (final ApiContract contract : snapshot.system() == null ? List.<ApiContract>of()
            : snapshot.system().apiContracts()) {
            final Optional<ApiOperation> operation = contract.specification().operations().stream()
                .filter(candidate -> operationId(candidate).equals(id)).findFirst();
            if (operation.isPresent()) {
                final Optional<ContractProvider> provider = contract.providers().stream().filter(candidate -> candidate
                    .operations().stream().anyMatch(found -> found.found() && found.operation().equals(operation
                        .get()))).findFirst().or(() -> contract.providers().stream().findFirst());
                final View.OperationRow row = operationRow(snapshot, index, provider.map(
                    ContractProvider::application).orElse(""), operation.get(), provider.flatMap(found -> found
                        .operations().stream().filter(candidate -> candidate.operation().equals(operation.get()))
                        .findFirst()).map(OperationEndpoint::endpoint).orElse(null), 0);
                return new View.OperationDetail(row.ref(), row, contract.name(), List.of(), List.of(), null);
            }
        }
        throw unknown("operation " + id);
    }

    private View.OperationRow operationRow(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final String application, final ApiOperation operation, final ApiEndpoint endpoint, final int callers) {
        final boolean analysed = snapshot.application(application).map(loaded -> loaded.model() != null)
            .orElse(false);
        final ElementRef useCase = endpoint == null || !analysed ? null : startedUseCase(index, application,
            endpoint.method(), endpoint.verb(), endpoint.path());
        return new View.OperationRow(new ElementRef(ElementRef.Kind.OPERATION, application,
            operationId(operation), operation.operationId() == null ? operation.verb() + " " + operation.path()
                : operation.operationId()), snapshot.applications().containsKey(application)
                    ? ElementRef.application(application) : null, operation.verb(), operation.path(),
            endpoint == null ? null : new ElementRef(ElementRef.Kind.INTERFACE, application, endpoint.type(),
                ElementRef.simple(endpoint.type())), endpoint == null || endpoint.method().startsWith("<") ? null
                    : endpoint.method(), useCase, callers);
    }

    /** The frontends read in the last run. */
    private static List<AnalysedFrontend> readFrontends(final WorkspaceSnapshot snapshot) {
        return (snapshot.system() == null ? List.<AnalysedFrontend>of() : snapshot.system().frontends()).stream()
            .filter(AnalysedFrontend::read).toList();
    }

    /**
     * The descriptions of interfaces the frontends read, each once, with the backend it belongs to and the frontends
     * that read it; in the order the frontends name them, by the key of the specification.
     */
    private static Map<String, SpecificationUse> specificationUses(final WorkspaceSnapshot snapshot) {
        final SpecificationKeys keys = keys(snapshot);
        final Map<String, SpecificationUse> uses = new LinkedHashMap<>();
        for (final AnalysedFrontend frontend : readFrontends(snapshot)) {
            frontend.specifications().forEach((application, specs) -> specs.forEach(spec -> {
                final SpecificationUse use = uses.computeIfAbsent(keys.key(spec), key -> new SpecificationUse(key,
                    spec, application.isEmpty() ? null : application, new ArrayList<>(), null));
                if (!use.frontends().contains(frontend)) {
                    use.frontends().add(frontend);
                }
            }));
        }
        // the contracts of the system: a specification the frontends read keeps its backend
        for (final ApiContract contract : contracts(snapshot)) {
            final String provider = contract.providers().stream().sorted(Comparator.comparing(
                (ContractProvider candidate) -> !candidate.declared())).map(ContractProvider::application)
                .findFirst().orElse(null);
            final String key = keys.key(contract);
            final SpecificationUse read = uses.get(key);
            uses.put(key, read == null ? new SpecificationUse(key, contract.specification(), provider,
                new ArrayList<>(), contract) : new SpecificationUse(key, read.specification(), read.application()
                    == null ? provider : read.application(), read.frontends(), contract));
        }
        return uses;
    }

    private static List<ApiContract> contracts(final WorkspaceSnapshot snapshot) {
        return snapshot.system() == null ? List.of() : snapshot.system().apiContracts();
    }

    /** The keys of the specifications: the title, with the version where several contracts carry one title. */
    private static SpecificationKeys keys(final WorkspaceSnapshot snapshot) {
        return SpecificationKeys.of(contracts(snapshot));
    }

    /**
     * A description of interfaces as the frontends and the system use it.
     *
     * @param key           the key of the description in the views
     * @param specification the description
     * @param application   the backend it belongs to; {@code null} if none fits
     * @param frontends     the frontends that read it
     * @param contract      the contract of the system; {@code null} if it is none
     */
    private record SpecificationUse(String key, ApiSpecification specification, String application,
            List<AnalysedFrontend> frontends, ApiContract contract) {
    }

    private List<View.SpecificationRow> specificationRows(final WorkspaceSnapshot snapshot) {
        return specificationUses(snapshot).values().stream().map(use -> new View.SpecificationRow(
            specificationRef(use), use.application() != null && snapshot.applications().containsKey(use.application())
                ? ElementRef.application(use.application()) : null, use.specification().operations().size(),
            consumers(snapshot, use))).toList();
    }

    /** The frontends that read a description and the participants that use its contract, each once. */
    private static List<ElementRef> consumers(final WorkspaceSnapshot snapshot, final SpecificationUse use) {
        final Set<ElementRef> result = new LinkedHashSet<>();
        use.frontends().forEach(frontend -> result.add(frontendRef(frontend.name())));
        if (use.contract() != null) {
            use.contract().users().forEach(user -> result.add(participantRef(snapshot, user.participant())));
        }
        return List.copyOf(result);
    }

    /**
     * The specification an entry of the catalogue for an interface was read into.
     *
     * @param snapshot the open workspace
     * @param entity   the name of the entry
     * @return the specification; {@code null} if its definition gave none
     */
    static ElementRef catalogSpecification(final WorkspaceSnapshot snapshot, final String entity) {
        return (snapshot.system() == null ? List.<ApiContract>of() : snapshot.system().apiContracts()).stream()
            .filter(contract -> contract.origins().stream().anyMatch(origin -> origin
                instanceof ContractOrigin.Catalog catalog && catalog.entity().equals(entity)))
            .findFirst().map(contract -> specificationRef(specificationUses(snapshot).get(keys(snapshot)
                .key(contract))))
            .orElse(null);
    }

    /**
     * The specification a relation over an interface uses: the contract its caller uses with that client and its
     * callee provides.
     */
    private static ElementRef relationSpecification(final WorkspaceSnapshot snapshot,
            final Map<String, SpecificationUse> uses, final ExportedSystem.InterfaceLink link) {
        return snapshot.system().apiContracts().stream().filter(contract -> contract.provider(link.to()).isPresent()
            && contract.users().stream().anyMatch(user -> user.participant().equals(link.from())
                && usesClient(user, link.client()))).findFirst()
            .map(contract -> uses.values().stream().filter(use -> use.contract() == contract).findFirst()
                .map(ViewAssemblyService::specificationRef).orElse(null)).orElse(null);
    }

    /**
     * Whether a user of a contract reaches it with the client of a relation: a relation with a client only through
     * that client, so that of two contracts of one provider the one the client calls is named.
     */
    private static boolean usesClient(final ContractUser user, final String client) {
        if (client == null) {
            return true;
        }
        return user.via() instanceof UseVia.Client used && (used.client().qualifiedName().equals(client)
            || used.client().simpleName().equals(client));
    }

    /** An application, a frontend or another participant of the system by its name. */
    private static ElementRef participantRef(final WorkspaceSnapshot snapshot, final String name) {
        if (snapshot.applications().containsKey(name)) {
            return ElementRef.application(name);
        }
        final boolean frontend = snapshot.system() != null && snapshot.system().frontends().stream()
            .anyMatch(candidate -> candidate.name().equals(name));
        return frontend ? frontendRef(name) : new ElementRef(ElementRef.Kind.EXTERNAL, null, name, name);
    }

    /** The descriptions of interfaces the frontends read that belong to an application. */
    private List<View.SpecificationRow> specificationsOf(final WorkspaceSnapshot snapshot, final String application) {
        return specificationRows(snapshot).stream().filter(row -> row.provider() != null
            && row.provider().id().equals(application)).toList();
    }

    private static ElementRef specificationRef(final SpecificationUse use) {
        return new ElementRef(ElementRef.Kind.SPECIFICATION, use.application() == null ? "" : use.application(),
            use.key(), use.key());
    }

    private View.Specification specification(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final String name) {
        final SpecificationUse use = Optional.ofNullable(specificationUses(snapshot).get(name))
            .orElseThrow(() -> unknown("specification " + name));
        final Map<String, View.OperationRow> operations = new LinkedHashMap<>();
        final Set<ElementRef> routes = new LinkedHashSet<>();
        final List<View.CallRow> unmatched = new ArrayList<>();
        final List<View.FrontendFinding> findings = new ArrayList<>();
        final Set<String> identifiers = new LinkedHashSet<>();
        use.specification().operations().forEach(operation -> identifiers.add(operation.id()));
        final FrontendReach reach = new FrontendReach();
        for (final AnalysedFrontend frontend : use.frontends()) {
            for (final ApiMatch.OperationTarget target : frontend.match().operations()) {
                if (!use.specification().name().equals(target.operation().specification())) {
                    continue;
                }
                final View.OperationRow row = operationRow(snapshot, index, target.application(), target.operation(),
                    target.endpoint(), target.callers().size());
                operations.merge(row.ref().id(), row, (first, second) -> new View.OperationRow(first.ref(),
                    first.application(), first.method(), first.path(), first.endpoint(), first.handler(),
                    first.useCase(), first.callers() + second.callers()));
                if (!target.callers().isEmpty()) {
                    frontend.frontend().allRoutes().stream().filter(route -> route.component() != null
                        && reach.reach(frontend.frontend(), route).calls().stream()
                            .anyMatch(target.callers()::contains))
                        .forEach(route -> routes.add(routeRef(frontend.name(), route)));
                }
            }
            for (final ApiMatch.CallTarget target : frontend.match().calls()) {
                if (target.operation() == null && use.application() != null
                    && use.application().equals(target.application()) && !target.call().generated()) {
                    unmatched.add(new View.CallRow(target.call().owner(), target.call().member(),
                        target.call().verb(), target.call().path(), target.call().source().toString(), null));
                }
            }
            findings.addAll(findings(frontend.match().findings().stream()
                .filter(finding -> identifiers.contains(finding.element())).toList()));
        }
        final Path base = snapshot.workspace().directory().toAbsolutePath().normalize();
        final String source = use.specification().source();
        String file = null;
        try {
            final Path path = base.resolve(source).toAbsolutePath().normalize();
            file = files.modified(path).isPresent() ? link(snapshot, base, path) : null;
        } catch (final RuntimeException e) {
            // an artifact or an address, no file
        }
        final List<View.ContractProviderRow> providers = new ArrayList<>();
        final List<View.ContractUserRow> users = new ArrayList<>();
        final List<View.ContractDeviationRow> deviations = new ArrayList<>();
        if (use.contract() != null) {
            // the operations of the contract with the endpoints of its providers, where the frontends name none
            for (final ContractProvider provider : use.contract().providers()) {
                providers.add(new View.ContractProviderRow(participantRef(snapshot, provider.application()),
                    provider.declared(), (int) provider.covered(), provider.operations().size(), provider.operations()
                        .stream().filter(OperationEndpoint::found).map(OperationEndpoint::stage).distinct().sorted()
                        .map(MatchStage::label).toList()));
                for (final OperationEndpoint operation : provider.operations()) {
                    final View.OperationRow row = operationRow(snapshot, index, provider.application(),
                        operation.operation(), operation.endpoint(), 0);
                    operations.putIfAbsent(row.ref().id(), row);
                }
            }
            use.contract().specification().operations().stream().filter(operation -> operations.values().stream()
                .noneMatch(row -> row.ref().id().equals(operationId(operation)))).forEach(operation -> {
                    final View.OperationRow row = operationRow(snapshot, index, use.application() == null ? ""
                        : use.application(), operation, null, 0);
                    operations.putIfAbsent(row.ref().id(), row);
                });
            use.contract().users().forEach(user -> users.add(new View.ContractUserRow(participantRef(snapshot,
                user.participant()), user.via().type(), user.via() instanceof UseVia.Client client
                    ? client.client().qualifiedName() : user.via() instanceof UseVia.FrontendCall ? ""
                        : user.via().shown(), user.declared(), user.operations().stream().map(ApiOperation::id)
                            .toList())));
            use.contract().deviations().forEach(deviation -> deviations.add(new View.ContractDeviationRow(
                deviation.kind().label(), deviation.application().isEmpty() ? null : participantRef(snapshot,
                    deviation.application()), deviation.subject())));
        }
        return new View.Specification(specificationRef(use), source, file, use.application() != null
            && snapshot.applications().containsKey(use.application()) ? ElementRef.application(use.application())
                : null, List.copyOf(operations.values()), use.frontends().stream()
                    .map(frontend -> frontendRef(frontend.name())).toList(), List.copyOf(routes), unmatched,
            findings.stream().distinct().toList(), providers, users, deviations);
    }

    /** The identifier of an operation in the views: its description and its operation id or method and path. */
    private static String operationId(final ApiOperation operation) {
        return operation.specification() + "#" + (operation.operationId() == null
            ? operation.verb() + " " + operation.path() : operation.operationId());
    }

    private static ElementRef frontendRef(final String name) {
        return new ElementRef(ElementRef.Kind.FRONTEND, name, name, name);
    }

    private static ElementRef routeRef(final String frontend, final Route route) {
        return new ElementRef(ElementRef.Kind.ROUTE, frontend, route.id(), "/" + route.path());
    }

    /**
     * A component or service of a frontend. What has no page of its own leads to the frontend: a store, whose methods
     * the frontend lists, and the external components and services, marked as such.
     */
    private static ElementRef elementRef(final AnalysedFrontend frontend, final String name) {
        final FrontendApplication read = frontend.frontend();
        final boolean own = read.component(name).filter(component -> !component.external()).isPresent()
            || read.service(name).isPresent();
        if (own) {
            return new ElementRef(ElementRef.Kind.FRONTEND_ELEMENT, frontend.name(), name, name);
        }
        final boolean store = read.store().stream().anyMatch(element -> element.name().startsWith(name + "."));
        return new ElementRef(ElementRef.Kind.FRONTEND, frontend.name(), frontend.name(),
            store ? name : name + " (external)");
    }

    // ---------------------------------------------------------------------------------------------- frontend element

    private View.FrontendElement frontendElement(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final String name, final String element) {
        final AnalysedFrontend frontend = frontendOf(snapshot, name);
        final FrontendApplication read = frontend.frontend();
        final Optional<FrontendComponent> component = read.component(element).filter(found -> !found.external());
        final Optional<FrontendService> service = read.service(element);
        if (component.isEmpty() && service.isEmpty()) {
            throw unknown("component or service " + element + " of " + name);
        }
        final List<String> uses = new ArrayList<>();
        component.ifPresent(found -> {
            uses.addAll(found.children());
            uses.addAll(found.injected());
        });
        service.ifPresent(found -> uses.addAll(found.injected()));
        final List<String> usedBy = new ArrayList<>();
        read.components().stream().filter(candidate -> !candidate.external())
            .filter(candidate -> candidate.children().contains(element) || candidate.injected().contains(element))
            .forEach(candidate -> usedBy.add(candidate.name()));
        read.services().stream().filter(candidate -> candidate.injected().contains(element))
            .forEach(candidate -> usedBy.add(candidate.name()));
        final FrontendReach reach = new FrontendReach();
        final List<ElementRef> routes = read.allRoutes().stream().filter(route -> {
            final FrontendReach.Reached reached = reach.reach(read, route);
            return reached.components().contains(element)
                || reached.members().stream().anyMatch(member -> member.startsWith(element + "."))
                || reached.calls().stream().anyMatch(call -> call.owner().equals(element));
        }).map(route -> routeRef(name, route)).distinct().toList();
        final List<ApiCall> calls = read.calls().stream()
            .filter(call -> call.owner().equals(element) && !call.generated()).toList();
        final Map<String, View.OperationRow> operations = new LinkedHashMap<>();
        final List<View.CallRow> rows = callRows(snapshot, index, frontend, calls, operations);
        final SourceLocation source = component.map(FrontendComponent::source)
            .orElseGet(() -> service.get().source());
        final Drawing drawing = elementDrawing(snapshot, frontend, element, uses, usedBy, calls);
        return new View.FrontendElement(elementRef(frontend, element), frontendRef(name),
            component.isPresent() ? "COMPONENT" : "SERVICE", component.map(FrontendComponent::selector).orElse(null),
            source == null ? null : source.toString(), routes,
            uses.stream().distinct().map(used -> elementRef(frontend, used)).toList(),
            usedBy.stream().distinct().map(user -> elementRef(frontend, user)).toList(), rows,
            List.copyOf(operations.values()), drawing.nodes(), drawing.edges());
    }

    /** The calls as rows of a table, with the operation each one meets; collects these operations. */
    private List<View.CallRow> callRows(final WorkspaceSnapshot snapshot, final WorkspaceIndex index,
            final AnalysedFrontend frontend, final List<ApiCall> calls,
            final Map<String, View.OperationRow> operations) {
        final Map<ApiCall, ApiMatch.CallTarget> targets = new LinkedHashMap<>();
        frontend.match().calls().forEach(target -> targets.put(target.call(), target));
        final List<View.CallRow> rows = new ArrayList<>();
        for (final ApiCall call : calls) {
            final ApiMatch.CallTarget target = targets.get(call);
            ElementRef operation = null;
            if (target != null && target.operation() != null && target.application() != null) {
                final View.OperationRow row = operationRow(snapshot, index, target.application(),
                    target.operation(), target.endpoint(), 1);
                operations.putIfAbsent(row.ref().id(), row);
                operation = row.ref();
            }
            rows.add(new View.CallRow(call.owner(), call.member(), call.verb(), call.path(),
                call.source().toString(), operation));
        }
        return rows;
    }

    /**
     * The element drawn: what uses it above, it in the middle, what it uses below, all in the group of the frontend,
     * and the backends its calls reach, with the number of operations.
     */
    private static Drawing elementDrawing(final WorkspaceSnapshot snapshot, final AnalysedFrontend frontend,
            final String element, final List<String> uses, final List<String> usedBy, final List<ApiCall> calls) {
        final Map<String, View.Node> nodes = new LinkedHashMap<>();
        final Map<String, View.Edge> edges = new LinkedHashMap<>();
        final String group = "frontend";
        final FrontendApplication read = frontend.frontend();
        nodes.put(group, new View.Node(group, frontendRef(frontend.name()), frontend.name(), "Frontend", null,
            "AGGREGATE"));
        final String self = "element:" + element;
        nodes.put(self, new View.Node(self, elementRef(frontend, element), element, null, group, "ROOT"));
        // a widely used service would make the drawing very wide: the first users, the rest as one box
        final List<String> drawnUsers = usedBy.stream().distinct().limit(DRAWN_USERS).toList();
        for (final String user : drawnUsers) {
            nodes.putIfAbsent("element:" + user, new View.Node("element:" + user, elementRef(frontend, user), user,
                null, group, read.service(user).isPresent() ? "PORT" : "TYPE"));
            edges.putIfAbsent(user + "|" + element, new View.Edge("element:" + user, self, null,
                read.service(element).isEmpty()));
        }
        final long more = usedBy.stream().distinct().count() - drawnUsers.size();
        if (more > 0) {
            nodes.put("element:+more", new View.Node("element:+more", elementRef(frontend, element), "+" + more,
                null, group, "NEIGHBOUR"));
            edges.put("+more|" + element, new View.Edge("element:+more", self, null, read.service(element).isEmpty()));
        }
        for (final String used : uses) {
            final boolean isService = read.service(used).isPresent();
            nodes.putIfAbsent("element:" + used, new View.Node("element:" + used, elementRef(frontend, used), used,
                null, group, isService ? "PORT" : "TYPE"));
            edges.putIfAbsent(element + "|" + used, new View.Edge(self, "element:" + used, null, !isService));
        }
        final Map<String, Set<String>> perBackend = new LinkedHashMap<>();
        for (final ApiMatch.CallTarget target : frontend.match().calls()) {
            if (target.application() != null && target.operation() != null && calls.contains(target.call())) {
                perBackend.computeIfAbsent(target.application(), application -> new LinkedHashSet<>())
                    .add(target.operation().id());
            }
        }
        perBackend.forEach((application, operations) -> {
            nodes.putIfAbsent("backend:" + application, new View.Node("backend:" + application,
                snapshot.applications().containsKey(application) ? ElementRef.application(application)
                    : new ElementRef(ElementRef.Kind.EXTERNAL, null, application, application), application,
                null, null, "NEIGHBOUR"));
            edges.putIfAbsent(element + "|" + application, new View.Edge(self, "backend:" + application,
                String.valueOf(operations.size()), false));
        });
        return new Drawing(List.copyOf(nodes.values()), List.copyOf(edges.values()));
    }

    private static List<View.FrontendFinding> findings(final List<ApiFinding> findings) {
        return findings.stream().map(finding -> new View.FrontendFinding(finding.kind().name()
            .toLowerCase(Locale.ROOT).replace('_', '-'), finding.element(), finding.reason())).toList();
    }

    private List<ApplicationCard.FileLink> pictures(final WorkspaceSnapshot snapshot, final Path directory,
            final String name, final String title) {
        final Path base = snapshot.workspace().directory().toAbsolutePath().normalize();
        final String nomnoml = written(snapshot, base, directory, name + ".svg");
        // without rendered images the page drawing the nomnoml text and the PlantUML text stand for them
        final String plantUml = Optional.ofNullable(written(snapshot, base, directory, name + ".plantuml.svg"))
            .orElseGet(() -> written(snapshot, base, directory, name + ".puml"));
        final String page = written(snapshot, base, directory, name + ".html");
        if (nomnoml == null && plantUml == null && page == null) {
            return List.of();
        }
        return List.of(new ApplicationCard.FileLink(title, nomnoml == null ? page : nomnoml, plantUml));
    }

    /** A part of a file name as the diagrams of frontends use it: lower case, letters, digits and hyphens. */
    private static String fileName(final String text) {
        final String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return cleaned.isEmpty() ? "root" : cleaned;
    }

    // ---------------------------------------------------------------------------------------------- helpers

    private static LoadedApplication loaded(final WorkspaceSnapshot snapshot, final String application) {
        return snapshot.application(application).orElseThrow(() -> unknown("application " + application));
    }

    private static LoadedApplication model(final WorkspaceSnapshot snapshot, final String application) {
        final LoadedApplication loaded = loaded(snapshot, application);
        if (loaded.model() == null) {
            throw unknown("model export of " + application);
        }
        return loaded;
    }

    /**
     * The images of the diagrams of an application that a predicate picks, as the model export names them: each
     * with the image from nomnoml and the one from PlantUML, relative to the folder of the workspace. Nothing is
     * derived from file names.
     */
    private List<ApplicationCard.FileLink> pictures(final WorkspaceSnapshot snapshot,
            final LoadedApplication loaded, final Predicate<ExportedViews.Diagram> which) {
        if (loaded.model() == null) {
            return List.of();
        }
        final Path base = snapshot.workspace().directory().toAbsolutePath().normalize();
        final Path output = loaded.application().output().directory();
        final List<ApplicationCard.FileLink> links = new ArrayList<>();
        for (final ExportedViews.Diagram diagram : loaded.model().views().diagrams()) {
            if (which.test(diagram)) {
                final String nomnoml = inWorkspace(snapshot, base, output, diagram.nomnoml());
                final String plantUml = inWorkspace(snapshot, base, output, diagram.plantUml());
                if (nomnoml != null || plantUml != null) {
                    links.add(new ApplicationCard.FileLink(diagram.title(), nomnoml, plantUml));
                }
            }
        }
        return links;
    }

    /** The two images of the system overview, each in both forms if written. */
    private List<ApplicationCard.FileLink> systemPictures(final WorkspaceSnapshot snapshot, final Path directory) {
        final Path base = snapshot.workspace().directory().toAbsolutePath().normalize();
        final List<ApplicationCard.FileLink> links = new ArrayList<>();
        for (final String name : List.of("system-components", "system-context-map")) {
            final String nomnoml = written(snapshot, base, directory, name + ".svg");
            final String plantUml = written(snapshot, base, directory, name + ".plantuml.svg");
            if (nomnoml != null || plantUml != null) {
                links.add(new ApplicationCard.FileLink(name, nomnoml, plantUml));
            }
        }
        return links;
    }

    private String written(final WorkspaceSnapshot snapshot, final Path base, final Path directory,
            final String name) {
        final Path file = directory.resolve(name).toAbsolutePath().normalize();
        return files.modified(file).isPresent() ? link(snapshot, base, file) : null;
    }

    private static String inWorkspace(final WorkspaceSnapshot snapshot, final Path base, final Path output,
            final String path) {
        return path == null ? null : link(snapshot, base, output.resolve(path).toAbsolutePath().normalize());
    }

    /**
     * The link to a file of a run: its path relative to the folder of the workspace, with {@code ..} for a file in an
     * output folder outside of it. A file outside every folder a run writes to gets none.
     */
    private static String link(final WorkspaceSnapshot snapshot, final Path base, final Path file) {
        final boolean shown = snapshot.workspace().outputFolders().stream().anyMatch(file::startsWith);
        return shown ? base.relativize(file).toString().replace('\\', '/') : null;
    }

    private static List<ApplicationCard.FileLink> join(final List<ApplicationCard.FileLink> first,
            final List<ApplicationCard.FileLink> second) {
        final List<ApplicationCard.FileLink> all = new ArrayList<>(first);
        all.addAll(second);
        return all;
    }

    /**
     * The files of an output folder worth a link: the pages and reports under the names dddlens gives them, then a
     * report under a name of its own ({@code reportName} of the configuration) with its HTML page, then the build log.
     */
    private List<String> outputFiles(final Path output) {
        final List<String> names = new ArrayList<>(OUTPUT_PAGES);
        for (final Path report : files.files(output, ".md")) {
            final String name = report.getFileName().toString();
            if (!names.contains(name) && !DIAGRAM_PAGES.contains(name)) {
                names.add(name.substring(0, name.length() - ".md".length()) + ".html");
                names.add(name);
            }
        }
        names.add(BUILD_LOG);
        return names;
    }

    private List<ApplicationCard.FileLink> existing(final WorkspaceSnapshot snapshot, final Path directory,
            final List<String> candidates) {
        final Path base = snapshot.workspace().directory().toAbsolutePath().normalize();
        final List<ApplicationCard.FileLink> links = new ArrayList<>();
        for (final String candidate : candidates) {
            final Path file = directory.resolve(candidate).toAbsolutePath().normalize();
            final String link = files.modified(file).isPresent() ? link(snapshot, base, file) : null;
            if (link != null) {
                links.add(new ApplicationCard.FileLink(file.getFileName().toString(), link));
            }
        }
        return links;
    }

    /** The tree of a delivery with the page and drawings of the last full run that show it. */
    /**
     * Adds to each path from outside the endpoints of the offered interfaces that its operations are, so that a click
     * leads to the interface with the operation marked. Method and path are compared leniently, see
     * {@link ApiPaths#sameOperation}.
     */
    private static DeploymentView.Reachability withEndpoints(final WorkspaceSnapshot snapshot,
            final DeploymentView.Reachability view) {
        final Map<String, List<ElementRef>> endpoints = new HashMap<>();
        final List<DeploymentView.AccessRow> rows = view.rows().stream().map(row -> {
            final List<ElementRef> offered = endpoints.computeIfAbsent(row.application().id(),
                application -> endpoints(snapshot, application));
            final List<ElementRef> found = new ArrayList<>();
            for (final String operation : row.operations()) {
                offered.stream().filter(endpoint -> ApiPaths.sameOperation(operation, endpoint.label())).findFirst()
                    .ifPresent(endpoint -> found.add(new ElementRef(endpoint.kind(), endpoint.application(),
                        endpoint.id(), operation)));
            }
            return row.withEndpoints(found);
        }).toList();
        return new DeploymentView.Reachability(view.application(), rows, view.findings());
    }

    /** The endpoints of the offered interfaces of an application; none without its model. */
    private static List<ElementRef> endpoints(final WorkspaceSnapshot snapshot, final String application) {
        final ExportedModel model = snapshot.application(application).map(LoadedApplication::model).orElse(null);
        if (model == null || model.edges() == null) {
            return List.of();
        }
        return model.edges().inbound().stream().flatMap(inbound -> inbound.apis().stream())
            .flatMap(api -> api.operations().stream().filter(operation -> operation.httpMethod() != null
                && operation.httpPath() != null).map(operation -> ElementRef.endpoint(application, api.type(),
                    operation.httpMethod(), operation.httpPath()))).toList();
    }

    private DeploymentView.Tree deploymentTree(final WorkspaceSnapshot snapshot, final DeploymentView.Tree tree) {
        final String name = ResourceTreeDrawing.id(tree.environment(),
            tree.application().application());
        return new DeploymentView.Tree(tree.environment(), tree.application(), tree.environments(), tree.sources(),
            tree.frames(), tree.edges(), existing(snapshot, snapshot.workspace().system().output(), List.of(name
                + ".html", name + ".puml", name + ".nomnoml")));
    }

    /** A file of a copy of the deliveries, with the page of the file on its Git host. */
    private DeploymentView.SourceFile deploymentSource(final WorkspaceSnapshot snapshot,
            final DeploymentQuery.Source query) {
        if (copies == null) {
            throw unknown("file of the deliveries");
        }
        final DeploymentSourceLocator.Located located = copies.locate(snapshot, query.repository(), query.ref(),
            query.path());
        final String text = files.read(located.file()).orElseThrow(() -> unknown("file " + query.path() + " of "
            + query.repository()));
        final String ref = query.ref() == null ? "" : query.ref();
        return new DeploymentView.SourceFile(query.repository(), ref, located.commit(), query.path(), text,
            SourceLinks.hosted(query.repository(), null, located.commit() == null ? ref : located.commit(),
                query.path(), 0).orElse(null));
    }

    private static DddlensException unknown(final String what) {
        return new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown " + what);
    }
}
