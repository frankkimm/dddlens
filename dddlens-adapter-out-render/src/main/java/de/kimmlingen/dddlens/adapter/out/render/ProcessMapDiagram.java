package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.adapter.out.render.picture.Box;
import de.kimmlingen.dddlens.adapter.out.render.picture.ClassDiagram;
import de.kimmlingen.dddlens.adapter.out.render.picture.Edge;
import de.kimmlingen.dddlens.adapter.out.render.picture.Frame;
import de.kimmlingen.dddlens.adapter.out.render.picture.Item;
import de.kimmlingen.dddlens.adapter.out.render.picture.Layout;
import de.kimmlingen.dddlens.adapter.out.render.picture.NomnomlWriter;
import de.kimmlingen.dddlens.adapter.out.render.picture.PlantUmlWriter;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The process map of a system in the picture model: a column per application with its processes below each other,
 * the applications performing their steps, the systems the steps call with interface or channel, call activities and
 * messages as arrows across the columns; processes the code does not deploy are drawn dashed.
 */
final class ProcessMapDiagram {

    /** Base name of the files of the process map. */
    static final String NAME = "system-process-map";

    private static final String PROCESS = "PS";
    private static final String NOT_DEPLOYED = "PN";
    private static final String APPLICATION = "AM";
    private static final String FRAME = "ND";

    private ProcessMapDiagram() {
    }

    /**
     * Draws the process map.
     *
     * @param system the system
     * @param texts  the texts in the language of the output
     * @return the diagram; empty if no application has processes
     */
    static Optional<FrontendDiagrams.Texts> of(final SystemModel system, final SystemTexts texts) {
        if (system.processLinks().isEmpty()) {
            return Optional.empty();
        }
        final Set<String> applications = new LinkedHashSet<>();
        system.processLinks().forEach(link -> applications.add(link.application()));
        system.processLinks().forEach(link -> applications.addAll(link.applications()));
        final Map<String, List<Item>> columns = new LinkedHashMap<>();
        applications.forEach(application -> columns.put(application, new ArrayList<>()));
        final Map<String, String> processes = new LinkedHashMap<>();
        for (final ProcessLink link : system.processLinks()) {
            final String id = "p" + (processes.size() + 1);
            processes.put(link.application() + "#" + link.process(), id);
            columns.get(link.application()).add(new Box(id, link.name(), link.deployed() ? PROCESS : NOT_DEPLOYED,
                link.deployed() ? "Process" : "ProcessNotDeployed", link.deployed() ? List.of(List.of(link.process()))
                    : List.of(List.of(link.process()), List.of(texts.get("processNotDeployed")))));
        }
        final Map<String, String> boxes = new LinkedHashMap<>();
        // an external system reached by a step is named as such, not as application
        final Set<String> externals = new LinkedHashSet<>();
        system.participants().stream().filter(SystemParticipant.ExternalParticipant.class::isInstance)
            .forEach(participant -> externals.add(participant.name()));
        final Function<String, String> label = name -> texts.get(externals.contains(name) ? "processExternal"
            : "processApplication");
        final Set<String> edges = new LinkedHashSet<>();
        final List<Item> lines = new ArrayList<>();
        for (final ProcessLink link : system.processLinks()) {
            final String process = processes.get(link.application() + "#" + link.process());
            for (final String performer : link.performers()) {
                if (!performer.equals(link.application())) {
                    add(lines, edges, new Edge(application(performer, columns, boxes, label), process,
                        Edge.Kind.CALLS, texts.get("processPerforms")));
                }
            }
            // the systems the steps call, from the process with the interface or channel; an application reached
            // otherwise from the code of a performer keeps the arrow from that application
            final Set<String> called = new LinkedHashSet<>();
            link.stepCalls().forEach(call -> {
                called.add(call.participant());
                add(lines, edges, new Edge(process, application(call.participant(), columns, boxes, label),
                    Edge.Kind.CALLS, call.targetName().isEmpty() ? texts.get("processCalls") : call.targetName()));
            });
            for (final String performer : link.performers()) {
                link.reached().stream().filter(reached -> !called.contains(reached)).forEach(reached -> add(lines,
                    edges, new Edge(application(performer, columns, boxes, label), application(reached, columns,
                        boxes, label), Edge.Kind.CALLS, texts.get("processCalls"))));
            }
            link.calls().stream().filter(ProcessLink.Call::known).forEach(call -> add(lines, edges, new Edge(process,
                processes.get(call.application() + "#" + call.key()), Edge.Kind.CALLS, texts.get("processStarts"))));
            link.messages().forEach(message -> add(lines, edges, new Edge(process, processes.get(
                message.application() + "#" + message.process()), Edge.Kind.DEPENDS, message.message())));
        }
        final List<Item> items = new ArrayList<>();
        columns.forEach((application, inner) -> {
            if (!inner.isEmpty()) {
                items.add(new Frame("f" + (items.size() + 1), application, FRAME, "Application", inner));
            }
        });
        items.addAll(lines);
        final String title = texts.get("processMap");
        final ClassDiagram diagram = new ClassDiagram(ClassDiagram.Family.PROCESS_MAP, Layout.DOWN, items)
            .completed(title, "", null);
        return Optional.of(new FrontendDiagrams.Texts(NAME, title, new NomnomlWriter().write(diagram),
            new PlantUmlWriter().write(diagram), Map.of()));
    }

    /** The box of an application or external system in its column, added on first use. */
    private static String application(final String name, final Map<String, List<Item>> columns,
            final Map<String, String> boxes, final Function<String, String> label) {
        return boxes.computeIfAbsent(name, ignored -> {
            final String id = "a" + (boxes.size() + 1);
            columns.get(name).add(new Box(id, name, APPLICATION, "Application", List.of(List.of(label.apply(
                name)))));
            return id;
        });
    }

    private static void add(final List<Item> lines, final Set<String> seen, final Edge edge) {
        if (seen.add(edge.from() + ">" + edge.to() + ">" + edge.label())) {
            lines.add(edge);
        }
    }
}
