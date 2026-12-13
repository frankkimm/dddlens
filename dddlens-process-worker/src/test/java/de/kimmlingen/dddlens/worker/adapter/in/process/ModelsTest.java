package de.kimmlingen.dddlens.worker.adapter.in.process;

import de.kimmlingen.dddlens.worker.application.steps.DocumentationStep;
import de.kimmlingen.dddlens.worker.bootstrap.WorkerMainAccess;
import de.kimmlingen.dddlens.worker.domain.AnalysisFailure;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Models of the process")
class ModelsTest {

    private static final String BPMN = "http://www.omg.org/spec/BPMN/20100524/MODEL";

    private static final String ZEEBE = "http://camunda.org/schema/zeebe/1.0";

    private static final String DI = "http://www.omg.org/spec/BPMN/20100524/DI";

    @Test
    @DisplayName("has one step per service task and one service task per step")
    void shouldHaveOneStepPerServiceTask() throws Exception {
        final Set<String> types = new TreeSet<>();
        for (final String model : List.of(DocumentationWorkers.MAIN_MODEL, DocumentationWorkers.CHARTS_MODEL)) {
            final NodeList definitions = read(model).getElementsByTagNameNS(ZEEBE, "taskDefinition");
            for (int i = 0; i < definitions.getLength(); i++) {
                types.add(((Element) definitions.item(i)).getAttribute("type"));
            }
        }

        assertThat(types).containsExactlyInAnyOrderElementsOf(WorkerMainAccess.steps().stream()
            .map(DocumentationStep::type).toList());
    }

    @Test
    @DisplayName("matches the error of the analysis, the call and the message with the code")
    void shouldMatchErrorCallAndMessage() throws Exception {
        final Document main = read(DocumentationWorkers.MAIN_MODEL);
        final Document charts = read(DocumentationWorkers.CHARTS_MODEL);

        assertThat(attribute(main, BPMN, "error", "errorCode")).isEqualTo(AnalysisFailure.FAILED);
        assertThat(attribute(main, ZEEBE, "calledElement", "processId")).isEqualTo(attribute(charts, BPMN,
            "process", "id"));
        assertThat(attribute(main, BPMN, "message", "name")).isEqualTo("commit-gepusht");
    }

    @Test
    @DisplayName("draws every element and every flow")
    void shouldDrawEveryElement() throws Exception {
        for (final String model : List.of(DocumentationWorkers.MAIN_MODEL, DocumentationWorkers.CHARTS_MODEL)) {
            final Document document = read(model);
            final Set<String> drawn = new TreeSet<>();
            for (final String tag : List.of("BPMNShape", "BPMNEdge")) {
                final NodeList shapes = document.getElementsByTagNameNS(DI, tag);
                for (int i = 0; i < shapes.getLength(); i++) {
                    drawn.add(((Element) shapes.item(i)).getAttribute("bpmnElement"));
                }
            }
            final List<String> elements = new ArrayList<>();
            final NodeList all = document.getElementsByTagNameNS(BPMN, "*");
            for (int i = 0; i < all.getLength(); i++) {
                final Element element = (Element) all.item(i);
                final String parent = element.getParentNode().getLocalName();
                if (("process".equals(parent) || "collaboration".equals(parent)) && element.hasAttribute("id")) {
                    elements.add(element.getAttribute("id"));
                }
            }

            assertThat(drawn).as(model).containsAll(elements);
        }
    }

    private static String attribute(final Document document, final String namespace, final String tag,
            final String name) {
        return ((Element) document.getElementsByTagNameNS(namespace, tag).item(0)).getAttribute(name);
    }

    private static Document read(final String model) throws Exception {
        final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        try (InputStream in = ModelsTest.class.getClassLoader().getResourceAsStream(model)) {
            if (in == null) {
                throw new IOException("missing " + model);
            }
            return factory.newDocumentBuilder().parse(in);
        }
    }
}
