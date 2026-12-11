package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionEffect;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import de.kimmlingen.dddlens.domain.convention.RedundantEntry;
import java.util.ArrayList;
import java.util.List;

/**
 * Section of the report that names what the conventions did: the conventions that decided something with their
 * effect, the switched off ones and the entries of the configuration a convention covers ("can be left out").
 * Empty if the conventions did nothing, so that reports of complete configurations stay as they were.
 */
public final class ConventionSection {

    private ConventionSection() {
    }

    /**
     * Renders the section.
     *
     * @param report what the conventions did
     * @param labels labels in the language of the report
     * @return Markdown lines, starting with the heading; empty if there is nothing to report
     */
    public static List<String> lines(final ConventionReport report, final Labels labels) {
        final List<String> out = new ArrayList<>();
        if (report.isEmpty()) {
            return out;
        }
        out.add("## " + labels.get("conventions.title"));
        out.add("");
        if (!report.effects().isEmpty()) {
            out.add("| " + labels.get("conventions.convention") + " | " + labels.get("conventions.count") + " | "
                + labels.get("conventions.examples") + " |");
            out.add("|---|---|---|");
            for (final ConventionEffect effect : report.effects()) {
                out.add("| `" + effect.convention().id() + "` | " + effect.count() + " | " + String.join(", ",
                    effect.examples().stream().map(example -> "`" + example + "`").toList()) + " |");
            }
            out.add("");
        }
        for (final Convention convention : report.switchedOff()) {
            out.add("- " + labels.get("conventions.switchedOff", "`" + convention.id() + "`"));
        }
        if (!report.switchedOff().isEmpty()) {
            out.add("");
        }
        if (!report.redundant().isEmpty()) {
            out.add("### " + labels.get("conventions.redundant"));
            out.add("");
            out.add("| " + labels.get("conventions.section") + " | " + labels.get("conventions.entry") + " | "
                + labels.get("conventions.coveredBy") + " |");
            out.add("|---|---|---|");
            for (final RedundantEntry entry : report.redundant()) {
                out.add("| `" + entry.section() + "` | `" + entry.entry() + "` | `" + entry.coveredBy() + "` |");
            }
            out.add("");
        }
        while (!out.isEmpty() && out.getLast().isEmpty()) {
            out.removeLast();
        }
        return out;
    }
}
