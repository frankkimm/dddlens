package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.ModelImage;
import de.kimmlingen.dddlens.domain.documentation.ProcessSection;
import de.kimmlingen.dddlens.domain.process.ElementKind;
import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessVersion;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The images of the processes of an application: one per version that carries a drawing, under
 * {@code processes/<key>.bpmn.svg} and {@code processes/<key>@<number>.bpmn.svg}. Each element of the leading
 * version links to its row on the architecture page.
 */
final class ProcessImages {

    private ProcessImages() {
    }

    /**
     * The images to render.
     *
     * @param facts the processes
     * @param page  file of the architecture page the elements link to, relative to the output folder; {@code null}
     *              for no links
     * @return one image per version with a drawing
     */
    static List<ModelImage> of(final ProcessFacts facts, final String page) {
        final List<ModelImage> images = new ArrayList<>();
        if (facts == null) {
            return images;
        }
        for (final ProcessEntry entry : facts.entries()) {
            final List<ProcessVersion> versions = entry.versions();
            for (int index = 0; index < versions.size(); index++) {
                final ProcessVersion version = versions.get(index);
                if (!version.model().hasLayout() || version.model().text().isEmpty()) {
                    continue;
                }
                final String path = ProcessFacts.copyPath(entry.key(), index) + ".svg";
                images.add(new ModelImage("process-" + entry.key() + (index == 0 ? "" : "@" + (index + 1)), path,
                    entry.process().label(), version.model().text(), page == null || index > 0 ? Map.of()
                        : links(entry, "../" + page)));
            }
        }
        return images;
    }

    private static Map<String, String> links(final ProcessEntry entry, final String page) {
        final Map<String, String> links = new LinkedHashMap<>();
        for (final ProcessElement element : entry.process().elements()) {
            if (element.kind() != ElementKind.ANNOTATION) {
                links.put(element.id(), page + "#" + ProcessSection.anchor(entry.key(), element.id()));
            }
        }
        return links;
    }
}
