package de.kimmlingen.dddlens.domain.deployment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Finds the line of a template where a rendered resource comes from: the line naming its kind, counted in the order
 * the resources of the template were rendered. A template that writes its kind only through an expression yields the
 * first line.
 */
public final class TemplateLines {

    private TemplateLines() {
    }

    /**
     * Sets the line of each resource whose template is known.
     *
     * @param resources the resources in the order they were rendered
     * @param templates the text of a template by its path in the chart; empty if it cannot be read
     * @return the resources with their lines, in the same order
     */
    public static List<Resource> locate(final List<Resource> resources,
            final Function<String, Optional<String>> templates) {
        final Map<String, String[]> texts = new HashMap<>();
        final Map<String, Integer> seen = new HashMap<>();
        return resources.stream().map(resource -> {
            if (resource.template() == null) {
                return resource;
            }
            final String[] lines = texts.computeIfAbsent(resource.template(), template -> templates.apply(template)
                .map(text -> text.split("\\R", -1)).orElse(new String[0]));
            if (lines.length == 0) {
                return resource;
            }
            final int occurrence = seen.merge(resource.template() + "|" + resource.kind(), 1, Integer::sum);
            return resource.at(line(lines, resource.kind(), occurrence));
        }).toList();
    }

    /**
     * Finds the line naming a kind.
     *
     * @param lines      the lines of the template
     * @param kind       the kind
     * @param occurrence which of the documents of that kind, from 1
     * @return the line from 1; 1 if not found
     */
    static int line(final String[] lines, final String kind, final int occurrence) {
        final Pattern pattern = Pattern.compile("^kind:\\s*[\"']?" + Pattern.quote(kind) + "[\"']?\\s*(#.*)?$");
        int found = 0;
        for (int i = 0; i < lines.length; i++) {
            if (pattern.matcher(lines[i].strip()).matches() && ++found == occurrence) {
                return i + 1;
            }
        }
        return 1;
    }
}
