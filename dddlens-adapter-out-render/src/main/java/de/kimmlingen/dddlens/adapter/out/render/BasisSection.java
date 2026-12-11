package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.rolemodel.model.InputBasis;
import de.kimmlingen.dddlens.application.rolemodel.model.LombokUse;
import de.kimmlingen.dddlens.application.rolemodel.model.RepositoryOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceReport;
import de.kimmlingen.dddlens.application.service.Labels;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;

/**
 * Section of the reports that names where the classes came from: the classes of a project directory, the sources
 * compiled by dddlens or a fetched repository, and what the sources did not show. Empty for the earlier ways, so
 * that their reports stay as they were.
 */
public final class BasisSection {

    private BasisSection() {
    }

    /**
     * Renders the section.
     *
     * @param basis  where the classes came from
     * @param labels labels in the language of the report
     * @return Markdown lines, starting with the heading; empty if the basis is not named
     */
    public static List<String> lines(final InputBasis basis, final Labels labels) {
        final List<String> out = new ArrayList<>();
        if (basis == null || !basis.named()) {
            return out;
        }
        out.add("## " + labels.get("basis.title"));
        out.add("");
        out.add("- " + labels.get("basis.kind") + ": " + labels.get("basis.kind." + basis.kind().fileName())
            + (basis.reason() == null ? "" : " (" + basis.reason() + ")"));
        final RepositoryOrigin repository = basis.repository();
        if (repository != null) {
            out.add("- " + labels.get("basis.repository") + ": " + repository.url() + " @ `" + repository.commit()
                + "`" + (repository.requested().equals(repository.commit()) ? ""
                    : " (" + repository.requested() + ")"));
        }
        final SourceReport sources = basis.sources();
        if (sources == null) {
            return out;
        }
        out.add("- " + labels.get("basis.counts", sources.filesRead(), sources.skippedFiles().size(),
            sources.missingTypes().size()));
        if (sources.lombok().mode() != LombokUse.Mode.NONE) {
            out.add("- " + labels.get("basis.lombok", sources.lombok().version(),
                labels.get("basis.lombok." + sources.lombok().mode().fileName())));
        }
        missing(sources, labels, out);
        list(out, labels.get("basis.uncompilable"), sources.uncompilableMethods().stream().toList());
        list(out, labels.get("basis.skipped"), sources.skippedFiles().stream()
            .map(file -> file.path() + " – " + labels.get("basis.skipped." + file.reason().fileName())).toList());
        list(out, labels.get("basis.unresolved"), sources.unresolvedDependencies());
        return out;
    }

    private static void missing(final SourceReport sources, final Labels labels, final List<String> out) {
        if (sources.missingTypes().isEmpty()) {
            return;
        }
        out.add("");
        out.add("### " + labels.get("basis.missing"));
        out.add("");
        out.add(labels.get("basis.missing.hint"));
        out.add("");
        out.add("| " + labels.get("basis.missing.type") + " | " + labels.get("basis.missing.users") + " |");
        out.add("|---|---|");
        for (final Map.Entry<String, SortedSet<String>> entry : sources.missingTypes().entrySet()) {
            out.add("| `" + entry.getKey() + "` | " + String.join(", ", entry.getValue().stream()
                .map(user -> "`" + user + "`").toList()) + " |");
        }
    }

    private static void list(final List<String> out, final String heading, final List<String> entries) {
        if (entries.isEmpty()) {
            return;
        }
        out.add("");
        out.add("### " + heading);
        out.add("");
        entries.forEach(entry -> out.add("- `" + entry + "`"));
    }
}
