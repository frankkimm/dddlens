package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.adapter.out.render.picture.Legend;
import de.kimmlingen.dddlens.adapter.out.render.picture.NomnomlWriter;
import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Writes a PlantUML legend in the same structure as the nomnoml legend: with roles only a table with one coloured row
 * per stereotype; with further sections a table with one column per section ({@link LegendLayout#HORIZONTAL}) or the
 * sections one below the other ({@link LegendLayout#VERTICAL}).
 */
final class PlantUmlLegend {

    private PlantUmlLegend() {
    }

    /**
     * Writes the legend.
     *
     * @param title      title of the legend
     * @param rolesTitle title of the roles section, used with further sections
     * @param roles      stereotypes in legend order
     * @param colors     colour of each stereotype
     * @param sections   further sections; sections without entries are left out
     * @param layout     arrangement of the sections
     * @return lines from {@code legend} to {@code endlegend}; empty without any entry
     */
    static List<String> lines(final String title, final String rolesTitle, final List<String> roles,
            final Map<String, String> colors, final List<Legend.Section> sections, final LegendLayout layout) {
        final List<Legend.Section> texts = sections.stream().filter(s -> !s.entries().isEmpty()).toList();
        if (roles.isEmpty() && texts.isEmpty()) {
            return List.of();
        }
        final List<String> roleCells = roles.stream()
            .map(stereotype -> "<" + colors.getOrDefault(stereotype, "#FFFFFF") + "> " + stereotype).toList();
        final List<String> lines = new ArrayList<>();
        lines.add("legend top left");
        if (texts.size() + (roles.isEmpty() ? 0 : 1) == 1) {
            lines.add("|= " + title + " |");
            (roles.isEmpty() ? texts.getFirst().entries() : roleCells).forEach(cell -> lines.add("|" + cell(cell)
                + " |"));
            lines.add("endlegend");
            return lines;
        }
        lines.add("<b>" + title + "</b>");
        final List<String> titles = new ArrayList<>();
        final List<List<String>> columns = new ArrayList<>();
        if (!roles.isEmpty()) {
            titles.add(rolesTitle);
            columns.add(roleCells);
        }
        for (final Legend.Section section : texts) {
            final List<String> entries = section.entries();
            for (int from = 0; from < entries.size(); from += NomnomlWriter.ENTRIES_PER_COLUMN) {
                titles.add(section.title());
                columns.add(entries.subList(from, Math.min(from + NomnomlWriter.ENTRIES_PER_COLUMN, entries.size())));
            }
        }
        if (layout == LegendLayout.VERTICAL) {
            for (int c = 0; c < columns.size(); c++) {
                lines.add("|= " + titles.get(c) + " |");
                columns.get(c).forEach(cell -> lines.add("|" + cell(cell) + " |"));
            }
        } else {
            lines.add("|= " + String.join(" |= ", titles) + " |");
            final int rows = columns.stream().mapToInt(List::size).max().orElse(0);
            for (int r = 0; r < rows; r++) {
                final StringBuilder row = new StringBuilder("|");
                for (final List<String> column : columns) {
                    row.append(r < column.size() ? cell(column.get(r)) : " ").append(" |");
                }
                lines.add(row.toString());
            }
        }
        lines.add("endlegend");
        return lines;
    }

    private static String cell(final String text) {
        return text.startsWith("<") ? text : " " + text;
    }
}
