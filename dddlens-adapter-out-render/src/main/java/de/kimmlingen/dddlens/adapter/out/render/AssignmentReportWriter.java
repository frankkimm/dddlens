package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.context.PartitionAssignment;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Renders the assignment report as Markdown: summary, every type with its effective roles and sources, and all
 * findings. The output is deterministic.
 */
final class AssignmentReportWriter {

    private AssignmentReportWriter() {
    }

    /**
     * Renders the report.
     *
     * @param model  the model
     * @param labels labels in the configured language
     * @return the Markdown text
     */
    static String render(final ArchitectureModel model, final Labels labels) {
        return render(model, labels, List.of());
    }

    /**
     * Renders the report with the section about the views of the use cases.
     *
     * @param model  the model
     * @param labels labels in the configured language
     * @param views  views of the use cases; none leaves the section out
     * @return the report as Markdown
     */
    static String render(final ArchitectureModel model, final Labels labels, final List<UseCaseView> views) {
        return render(model, labels, views, List.of());
    }

    /**
     * Renders the report with the sections about the views of the use cases and the paths of handovers.
     *
     * @param model  the model
     * @param labels labels in the configured language
     * @param views  views of the use cases; none leaves the section out
     * @param paths  paths of handovers over tables to the channels; none leaves the section out
     * @return the report as Markdown
     */
    static String render(final ArchitectureModel model, final Labels labels, final List<UseCaseView> views,
            final List<HandoverDerivation.HandoverPath> paths) {
        final List<String> out = new ArrayList<>();
        out.add("# " + labels.get("report.title"));
        out.add("");
        out.add("## " + labels.get("report.summary"));
        out.add("");
        out.add("| " + labels.get("report.dddRole") + " / " + labels.get("report.hexagonalRole") + " | "
            + labels.get("report.count") + " |");
        out.add("|---|---:|");
        final Map<Role, Long> counts = new EnumMap<>(Role.class);
        model.roles().values().forEach(roles -> {
            roles.dddRole().ifPresent(role -> counts.merge(role.role(), 1L, Long::sum));
            roles.hexagonalRole().ifPresent(role -> counts.merge(role.role(), 1L, Long::sum));
        });
        counts.forEach((role, count) -> out.add("| " + role + " | " + count + " |"));
        for (final Severity severity : Severity.values()) {
            final long count = model.findings().stream().filter(finding -> finding.severity() == severity).count();
            out.add("| " + severity + " | " + count + " |");
        }
        // the key figures of the code, collected while reading the sources; missing when only archives were read
        if (model.code() != null) {
            out.add("| " + labels.get("report.code.files") + " | " + model.code().files() + " |");
            out.add("| " + labels.get("report.code.lines") + " | " + model.code().lines() + " |");
            if (!model.code().largest().isEmpty()) {
                out.add("| " + labels.get("report.code.largest") + " | " + String.join(", ", model.code().largest()
                    .stream().map(file -> "`" + file.type() + "` (" + file.lines() + ")").toList()) + " |");
            }
        }
        out.add("");
        out.add("## " + labels.get("report.types"));
        out.add("");
        final Partitioning partitioning = model.partitioning();
        final boolean parts = partitioning.declared();
        final String kind = partitioning.assignments().kind().fileName();
        out.add("| " + labels.get("report.type") + " | " + labels.get("report.dddRole") + " | "
            + labels.get("report.hexagonalRole") + " | " + labels.get("report.sources") + " | "
            + labels.get("report.overruled") + " |" + (parts ? " " + labels.get("report.part." + kind) + " |" : ""));
        out.add("|---|---|---|---|---|" + (parts ? "---|" : ""));
        model.roles().forEach((type, roles) -> out.add("| `" + type.qualifiedName() + "` | "
            + role(roles.ddd()) + " | " + role(roles.hexagonal()) + " | " + sources(roles) + " | "
            + overruled(roles, labels) + " |" + (parts ? " " + part(partitioning, type, labels) + " |" : "")));
        out.add("");
        if (parts) {
            PartitionReport.render(model, labels, out);
        }
        if (!partitioning.concepts().isEmpty()) {
            PartitionReport.renderConcepts(model, labels, out);
        }
        UseCaseReport.render(views, labels, out);
        UseCaseReport.renderHandovers(paths, labels, out);
        ChannelReport.render(model.adapters().channels(), labels, out);
        ProcessReport.render(model.processes(), labels, out);
        ModuleReport.render(model.modules(), labels, out);
        out.add("## " + labels.get("report.findings"));
        out.add("");
        if (model.findings().isEmpty()) {
            out.add(labels.get("report.none"));
        } else {
            out.add("| " + labels.get("report.severity") + " | " + labels.get("report.category") + " | "
                + labels.get("report.message") + " |");
            out.add("|---|---|---|");
            for (final Finding finding : model.findings()) {
                out.add("| " + finding.severity() + " | " + finding.category() + " | " + escape(message(finding, labels))
                    + " |");
            }
        }
        out.add("");
        return String.join("\n", out);
    }

    private static String part(final Partitioning partitioning, final TypeRef type, final Labels labels) {
        final PartitionAssignment assignment = partitioning.assignments().byType().get(type);
        if (assignment == null) {
            return "–";
        }
        return escape(assignment.partition()) + " (" + labels.get("report.basis." + assignment.basis().name())
            + (assignment.via() == null ? "" : " " + escape(assignment.via())) + ")";
    }

    private static String message(final Finding finding, final Labels labels) {
        final String key = "finding." + finding.category().code();
        return labels.contains(key)
            ? finding.category().code() + " " + labels.get(key, finding.arguments().toArray())
            : finding.message();
    }

    private static String role(final ResolvedRole role) {
        return role == null ? "" : role.role().name();
    }

    private static String sources(final ResolvedRoles roles) {
        final List<String> sources = new ArrayList<>();
        roles.dddRole().ifPresent(role -> sources.add(escape(role.effective().source().toString())));
        roles.hexagonalRole().ifPresent(role -> sources.add(escape(role.effective().source().toString())));
        return String.join("; ", sources);
    }

    private static String overruled(final ResolvedRoles roles, final Labels labels) {
        final List<RoleAssignment> overruled = new ArrayList<>();
        roles.dddRole().ifPresent(role -> overruled.addAll(role.overruled()));
        roles.hexagonalRole().ifPresent(role -> overruled.addAll(role.overruled()));
        return overruled.stream()
            .map(assignment -> assignment.role() + " (" + escape(assignment.source().toString()) + ")")
            .collect(Collectors.joining("; "));
    }

    private static String escape(final String text) {
        return text.replace("|", "\\|");
    }
}
