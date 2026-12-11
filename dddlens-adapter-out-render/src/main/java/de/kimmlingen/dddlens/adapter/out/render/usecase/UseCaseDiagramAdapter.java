package de.kimmlingen.dddlens.adapter.out.render.usecase;

import de.kimmlingen.dddlens.adapter.out.render.PictureCompletion;
import de.kimmlingen.dddlens.adapter.out.render.picture.Box;
import de.kimmlingen.dddlens.adapter.out.render.picture.ClassDiagram;
import de.kimmlingen.dddlens.adapter.out.render.picture.Edge;
import de.kimmlingen.dddlens.adapter.out.render.picture.Frame;
import de.kimmlingen.dddlens.adapter.out.render.picture.Item;
import de.kimmlingen.dddlens.adapter.out.render.picture.Layout;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.UseCaseDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.usecase.AccessKind;
import de.kimmlingen.dddlens.domain.usecase.CallEdge;
import de.kimmlingen.dddlens.domain.usecase.Certainty;
import de.kimmlingen.dddlens.domain.usecase.Continuation;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
import de.kimmlingen.dddlens.domain.usecase.OpenEnd;
import de.kimmlingen.dddlens.domain.usecase.Participant;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import de.kimmlingen.dddlens.domain.usecase.ViewLayer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Draws the view of a use case in the own diagram model: one frame per layer from left to right in the fixed order
 * of {@link ViewLayer}, inside a layer one frame per part of a partitioned application, the endpoints in a frame of
 * their own and the open ends as boxes of their own. Above the configured number of participants a layer shows the
 * first ones by name and one box for the rest; report and export stay complete.
 */
public class UseCaseDiagramAdapter implements UseCaseDiagramPort {

    private static final String FRAME = "AF";

    private final PictureCompletion completion = new PictureCompletion();

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Diagram> render(final List<UseCaseView> views, final ArchitectureModel model,
            final RenderingEnvironment environment) {
        final DddlensConfiguration configuration = environment.configuration();
        final DiagramNaming naming = DiagramNaming.of(configuration.output());
        final Labels labels = Labels.of(configuration.output().language());
        final Map<String, Integer> names = new HashMap<>();
        views.forEach(view -> names.merge(view.entry().name(), 1, Integer::sum));
        final List<Diagram> diagrams = new ArrayList<>();
        for (final UseCaseView view : views) {
            final String name = names.get(view.entry().name()) > 1 ? qualifiedName(view.entry().type())
                : view.entry().name();
            final DiagramSpec spec = new DiagramSpec(naming.id(DiagramKind.USE_CASE, name), DiagramKind.USE_CASE,
                labels.get("diagram.useCase", name), List.of(view.entry().type()));
            final DisplayProfile display = configuration.toDisplaySettings().profileFor(spec);
            diagrams.add(completion.complete(spec.withDisplay(display), picture(view, model, labels,
                configuration.diagrams().useCases().maxParticipantsPerLayer()), environment, null));
        }
        return diagrams;
    }

    /**
     * Builds the picture of one view.
     *
     * @param view    the view
     * @param model   the model, for the roles
     * @param labels  texts in the language of the output
     * @param maximum participants per layer shown before the rest is condensed
     * @return the picture
     */
    static ClassDiagram picture(final UseCaseView view, final ArchitectureModel model, final Labels labels,
            final int maximum) {
        final List<Item> items = new ArrayList<>();
        final Set<String> shown = new HashSet<>();
        final Map<String, String> names = displayNames(view);
        for (final ViewLayer layer : ViewLayer.values()) {
            final List<Participant> participants = view.in(layer);
            if (participants.isEmpty()) {
                continue;
            }
            final List<Participant> visible = participants.stream().limit(maximum).toList();
            final Map<String, List<Item>> byPart = new LinkedHashMap<>();
            final List<Item> direct = new ArrayList<>();
            for (final Participant participant : visible) {
                final Box box = box(participant, model.rolesOf(participant.type()), names);
                shown.add(box.id());
                final PartRef part = participant.part();
                if (part == null) {
                    direct.add(box);
                } else {
                    byPart.computeIfAbsent(part.name(), key -> new ArrayList<>()).add(box);
                }
            }
            final String layerId = "layer-" + layer.name().toLowerCase(Locale.ROOT);
            final List<Item> content = new ArrayList<>(direct);
            byPart.forEach((part, boxes) -> content.add(new Frame(layerId + "-" + part, part, FRAME, "Part",
                boxes)));
            if (participants.size() > visible.size()) {
                content.add(new Box(layerId + "-more", labels.get("useCase.more", participants.size()
                    - visible.size()), "ND", "More", null, null, null));
            }
            items.add(new Frame(layerId, labels.get("useCase.layer." + layer.name()), FRAME, "Layer", content));
        }
        if (!view.endpoints().isEmpty()) {
            final List<Item> endpoints = new ArrayList<>();
            for (final Endpoint endpoint : view.endpoints()) {
                endpoints.add(endpoint(endpoint, labels));
                shown.add(endpoint.id());
            }
            items.add(new Frame("endpoints", labels.get("useCase.endpoints"), FRAME, "Layer", endpoints));
        }
        for (final OpenEnd open : view.openEnds()) {
            final String id = "open-" + open.at().qualifiedName() + "-" + open.reason();
            items.add(new Box(id, labels.get("useCase.open", open.at().simpleName() + " – "
                + open.reason().name().toLowerCase(Locale.ROOT).replace('_', ' ')), "ND", "open", null, null, null));
            if (shown.contains(open.at().qualifiedName())) {
                items.add(new Edge(open.at().qualifiedName(), id, Edge.Kind.DEPENDS, null, null));
            }
            shown.add(id);
        }
        for (final CallEdge edge : view.edges()) {
            if (shown.contains(edge.from()) && shown.contains(edge.to())) {
                items.add(new Edge(edge.from(), edge.to(), edge.viaInterface() ? Edge.Kind.DEPENDS : Edge.Kind.CALLS,
                    null, null));
            }
        }
        continuations(view, "", labels, items, shown);
        return new ClassDiagram(ClassDiagram.Family.USE_CASE, Layout.DOWN, items);
    }

    /**
     * Draws the continuations of a view compactly: one frame per other application, one box per use case started
     * there with its aggregates and endpoints, and an edge from the client or channel; certain continuations solid,
     * possible and asynchronous ones dashed. Continuations of continuations follow, as far as computed.
     *
     * @param view   the view or a continued use case
     * @param from   key of the box the continuation starts at; empty for the endpoints of the view itself
     * @param labels texts
     * @param items  items of the picture
     * @param shown  keys of the boxes in the picture
     */
    private static void continuations(final UseCaseView view, final String from, final Labels labels,
            final List<Item> items, final Set<String> shown) {
        int index = 0;
        for (final Continuation continuation : view.continuations()) {
            final String frameId = (from.isEmpty() ? "continuation" : from) + "-" + continuation.application() + "-"
                + index++;
            final String source = from.isEmpty() ? endpointId(view, continuation.via()) : from;
            final List<Item> boxes = new ArrayList<>();
            final List<Item> edges = new ArrayList<>();
            for (final UseCaseView continued : continuation.views()) {
                final String id = frameId + "-" + continued.entry().type().qualifiedName();
                boxes.add(new Box(id, continued.entry().name(), "PP", "UseCase", List.of(
                    continued.aggregates().stream().map(aggregate -> aggregate.aggregate().simpleName()
                        + access(aggregate.access())).toList(),
                    continued.endpoints().stream().map(endpoint -> endpoint.name() + access(endpoint.access()))
                        .toList()), null, null));
                shown.add(id);
                if (source != null && shown.contains(source)) {
                    edges.add(new Edge(source, id, continuation.certainty() == Certainty.CERTAIN ? Edge.Kind.CALLS
                        : Edge.Kind.DEPENDS, continuation.certainty() == Certainty.ASYNC ? continuation.via() : null,
                        null));
                }
            }
            items.add(new Frame(frameId, labels.get("useCase.continuation", continuation.application(),
                labels.get("useCase.certainty." + continuation.certainty().name())), FRAME, "Application", boxes));
            items.addAll(edges);
            for (final UseCaseView continued : continuation.views()) {
                continuations(continued, frameId + "-" + continued.entry().type().qualifiedName(), labels, items,
                    shown);
            }
        }
    }

    private static String endpointId(final UseCaseView view, final String via) {
        return view.endpoints().stream().filter(endpoint -> endpoint.name().equals(via)).map(Endpoint::id)
            .findFirst().orElse(null);
    }

    private static String access(final AccessKind access) {
        return access == AccessKind.WRITE ? " (W)" : access == AccessKind.READ ? " (R)" : "";
    }

    private static Box box(final Participant participant, final ResolvedRoles roles,
            final Map<String, String> names) {
        final String[] style = style(participant.layer(), roles);
        return new Box(participant.type().qualifiedName(), names.get(participant.type().qualifiedName()), style[0],
            style[1], null, null, null);
    }

    /**
     * Style class and stereotype of a participant, from its layer and roles.
     */
    private static String[] style(final ViewLayer layer, final ResolvedRoles roles) {
        return switch (layer) {
            case INBOUND_ADAPTER -> new String[] {"CT", "Controller"};
            case INBOUND_PORT -> new String[] {"PP", "PrimaryPort"};
            case APPLICATION -> roles.has(Role.QUERY_HANDLER) ? new String[] {"QH", "QueryHandler"}
                : new String[] {"AS", "ApplicationService"};
            case DOMAIN -> roles.has(Role.AGGREGATE_ROOT) ? new String[] {"AR", "AggregateRoot"}
                : roles.has(Role.ENTITY) ? new String[] {"E", "Entity"} : new String[] {"DS", "DomainService"};
            case OUTBOUND_PORT -> roles.has(Role.REPOSITORY) ? new String[] {"R", "Repository"}
                : new String[] {"SP", "SecondaryPort"};
            case OUTBOUND_ADAPTER -> new String[] {"AD", "Adapter"};
            case PERSISTENCE -> new String[] {"JR", "JpaRepository"};
        };
    }

    /**
     * The label of a channel: its name, the contract channel it is assigned to and the types of its messages, which
     * its detail names after the technology and a colon, e.g. {@code orders.placed → Order events (OrderPlaced)}.
     */
    private static String channelLabel(final Endpoint endpoint) {
        final String detail = endpoint.detail();
        return endpoint.name() + (endpoint.contractChannel() == null ? "" : " → " + endpoint.contractChannel())
            + (detail == null || !detail.contains(": ") ? "" : " (" + detail.substring(detail.indexOf(": ") + 2)
                + ")");
    }

    private static Box endpoint(final Endpoint endpoint, final Labels labels) {
        final String letter = endpoint.access() == AccessKind.WRITE ? "W"
            : endpoint.access() == AccessKind.READ ? "R" : null;
        final String access = letter == null ? "" : endpoint.configured()
            ? " (" + letter + ", " + labels.get("useCase.accessConfigured") + ")" : " (" + letter + ")";
        return switch (endpoint.kind()) {
            case TABLE -> new Box(endpoint.id(), endpoint.name() + access, "TB", "Table", null, null, null);
            case DATABASE -> new Box(endpoint.id(), endpoint.name(), "TB", "Database", null, null, null);
            case EXTERNAL_SYSTEM -> new Box(endpoint.id(), endpoint.detail() == null ? endpoint.name()
                : endpoint.name() + " → " + endpoint.detail(), "RC", "ExternalSystem", null, null, null);
            case CHANNEL -> new Box(endpoint.id(), channelLabel(endpoint), "AM", "Channel", null, null, null);
            case UNANALYSED_APPLICATION -> new Box(endpoint.id(), endpoint.name(), "ND", "Application", null,
                null, null);
        };
    }

    /**
     * Simple names, with the last package segment where two participants share one.
     */
    private static Map<String, String> displayNames(final UseCaseView view) {
        final Map<String, Integer> counts = new HashMap<>();
        view.participants().forEach(participant -> counts.merge(participant.type().simpleName(), 1, Integer::sum));
        final Map<String, String> names = new HashMap<>();
        for (final Participant participant : view.participants()) {
            final TypeRef type = participant.type();
            names.put(type.qualifiedName(), counts.get(type.simpleName()) > 1 ? qualifiedName(type)
                : type.simpleName());
        }
        return names;
    }

    private static String qualifiedName(final TypeRef type) {
        final String packageName = type.packageName();
        final String last = packageName.substring(packageName.lastIndexOf('.') + 1);
        return last.isEmpty() ? type.simpleName() : last + "." + type.simpleName();
    }
}
