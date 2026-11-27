package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.module.ExternalDependency;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.ModuleCut;
import de.kimmlingen.dddlens.domain.module.ModuleDependency;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Section of the assignment report about the Maven modules: one row per module with its layer, the layers of its
 * types, the groups of its libraries and its dependencies; dependencies against the direction are marked. Below, the
 * modules that could be parts of their own.
 */
final class ModuleReport {

    private ModuleReport() {
    }

    /**
     * Appends the section; nothing with fewer than two analysed modules.
     *
     * @param facts  the modules
     * @param labels labels in the configured language
     * @param out    lines of the report
     */
    static void render(final ModuleFacts facts, final Labels labels, final List<String> out) {
        if (!facts.active()) {
            return;
        }
        out.add("## " + labels.get("report.modules"));
        out.add("");
        out.add(labels.get("report.modules.intro"));
        out.add("");
        out.add("| " + labels.get("report.modules.module") + " | " + labels.get("report.modules.layer") + " | "
            + labels.get("report.modules.shares") + " | " + labels.get("report.modules.libraries") + " | "
            + labels.get("report.modules.dependsOn") + " |");
        out.add("|---|---|---|---|---|");
        for (final ModuleInfo module : facts.modules()) {
            out.add("| " + module.name() + " | " + layer(module, labels) + " | " + module.shares().stream()
                .map(share -> labels.get("modules.layer." + share.layer().name()) + " " + share.count() + " (" + share.percent() + " %)")
                .collect(Collectors.joining(", ")) + " | " + module.external().stream()
                    .map(ExternalDependency::group).filter(LibraryGroup::blockedInDomain).distinct().sorted()
                    .map(LibraryGroup::name).collect(Collectors.joining(", ")) + " | "
                + facts.dependencies().stream().filter(dependency -> dependency.from().equals(module.name()))
                    .map(ModuleReport::dependency).collect(Collectors.joining(", ")) + " |");
        }
        out.add("");
        if (!facts.possibleParts().isEmpty()) {
            out.add("### " + labels.get("report.modules.possibleParts"));
            out.add("");
            out.add(labels.get("report.modules.possibleParts.intro"));
            out.add("");
            facts.possibleParts().forEach(part -> out.add("- " + part));
            out.add("");
        }
        cut(facts.cut(), labels, out);
    }

    /**
     * The cut by subject: the modules or aggregating modules that hold a subject each and the shared ones.
     */
    private static void cut(final ModuleCut cut, final Labels labels, final List<String> out) {
        if (!cut.sliced()) {
            return;
        }
        out.add("### " + labels.get("report.modules.cut"));
        out.add("");
        out.add(labels.get("report.modules.cut.intro"));
        out.add("");
        out.add("| " + labels.get("report.modules.cut.unit") + " | " + labels.get("report.modules.cut.kind") + " | "
            + labels.get("report.modules.cut.modules") + " |");
        out.add("|---|---|---|");
        cut.subjects().forEach(unit -> out.add("| " + unit.name() + " | " + labels.get("report.modules.cut.subject")
            + " | " + String.join(", ", unit.modules()) + " |"));
        cut.shared().forEach(unit -> out.add("| " + unit.name() + " | " + labels.get("report.modules.cut.shared")
            + " | " + String.join(", ", unit.modules()) + " |"));
        out.add("");
    }

    private static String layer(final ModuleInfo module, final Labels labels) {
        if (!module.analysed()) {
            return labels.get("report.modules.notAnalysed");
        }
        return labels.get("modules.layer." + module.layer().name()) + (module.configured() ? " (" + labels.get("report.modules.configured") + ")"
            : "");
    }

    private static String dependency(final ModuleDependency dependency) {
        return switch (dependency.assessment()) {
            case OUTWARD -> "**" + dependency.to() + "** (DDDLENS-126)";
            case ADAPTERS_COUPLED -> "**" + dependency.to() + "** (DDDLENS-127)";
            default -> dependency.to();
        };
    }
}
