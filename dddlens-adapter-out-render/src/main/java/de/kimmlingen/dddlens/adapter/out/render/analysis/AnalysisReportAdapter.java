package de.kimmlingen.dddlens.adapter.out.render.analysis;

import de.kimmlingen.dddlens.adapter.out.render.BasisSection;
import de.kimmlingen.dddlens.adapter.out.render.ConventionSection;
import de.kimmlingen.dddlens.adapter.out.render.MarkdownHtml;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.application.analysis.port.out.AnalysisReportPort;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.analysis.AdapterStructure;
import de.kimmlingen.dddlens.domain.analysis.AnalysisStatus;
import de.kimmlingen.dddlens.domain.analysis.ClassProposal;
import de.kimmlingen.dddlens.domain.analysis.ComparisonResult;
import de.kimmlingen.dddlens.domain.analysis.Confidence;
import de.kimmlingen.dddlens.domain.analysis.ConfigurationProposal;
import de.kimmlingen.dddlens.domain.analysis.DetailDeviation;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.IgnoreProposal;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileCharacteristic;
import de.kimmlingen.dddlens.domain.analysis.ProfileSelection;
import de.kimmlingen.dddlens.domain.analysis.RoleDeviation;
import de.kimmlingen.dddlens.domain.analysis.RuleProposal;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Writes the report of an analysis ({@code analysis-report.md}) in Markdown: summary, profiles, rules, single
 * assignments, scope and adapters, open points, deviations from an existing configuration and next steps. Every rule
 * and single assignment is listed with its matches, confidence and evidence, so that the user can check the
 * proposal.
 */
public class AnalysisReportAdapter implements AnalysisReportPort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document page(final Document report, final String language) {
        // The report lies in the folder analysis/ of the application; the link leads back to its overview.
        return new Document(PAGE, MarkdownHtml.page(report.content(), language, Labels.of(language).get(
            "index.back"), "../index.html"));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document report(final AnalysisOutcome outcome) {
        final Labels labels = Labels.of(outcome.options().language());
        final ConfigurationProposal proposal = outcome.proposal();
        final List<String> lines = new ArrayList<>();
        final Provenance provenance = outcome.provenance();
        lines.add("# " + labels.get("analysis.report.title", provenance.applicationName() == null
            ? proposal.basePackage() : provenance.applicationName()));
        summary(outcome, labels, lines);
        profiles(proposal, labels, lines);
        rules(proposal, labels, lines);
        singles(proposal, labels, lines);
        structure(proposal.structure(), labels, lines);
        partitions(proposal, labels, lines);
        open(proposal, labels, lines);
        if (outcome.comparison() != null || outcome.existingProblem() != null) {
            deviations(outcome, labels, lines);
        }
        final List<String> conventions = ConventionSection.lines(outcome.conventions(), labels);
        if (!conventions.isEmpty()) {
            lines.add("");
            lines.addAll(conventions);
        }
        nextSteps(outcome, labels, lines);
        final List<String> basis = BasisSection.lines(outcome.basis(), labels);
        if (!basis.isEmpty()) {
            lines.add("");
            lines.addAll(basis);
        }
        return new Document(FILE, String.join("\n", lines) + "\n");
    }

    private static void summary(final AnalysisOutcome outcome, final Labels labels, final List<String> lines) {
        final ConfigurationProposal proposal = outcome.proposal();
        final Provenance provenance = outcome.provenance();
        heading(labels.get("analysis.report.summary"), lines);
        lines.add("| | |");
        lines.add("|---|---|");
        row(lines, labels.get("analysis.report.application"), join(" ", provenance.applicationName(),
            provenance.applicationVersion()));
        row(lines, labels.get("analysis.report.dddlens"), provenance.dddlensVersion());
        row(lines, labels.get("analysis.report.status"), labels.get("analysis.report.status."
            + proposal.status().label()));
        row(lines, labels.get("analysis.report.profile"), labels.get(proposal.profileForced()
            ? "analysis.report.profile.given" : "analysis.report.profile.determined", proposal.selectedProfile()));
        row(lines, labels.get("analysis.report.basePackage"), code(proposal.basePackage()));
        final int open = proposal.open().size();
        row(lines, labels.get("analysis.report.inScope"), String.valueOf(proposal.scopeTypeCount()));
        row(lines, labels.get("analysis.report.fromProposal"), String.valueOf(proposal.scopeTypeCount() - open
            - proposal.codeRoleCount()));
        row(lines, labels.get("analysis.report.fromCode"), String.valueOf(proposal.codeRoleCount()));
        row(lines, labels.get("analysis.report.open"), String.valueOf(open));
        final List<String> written = new ArrayList<>();
        if (outcome.configurationFile() != null) {
            written.add(code(outcome.configurationFile()));
        }
        if (outcome.proposalFile() != null) {
            written.add(code(outcome.proposalFile()));
        }
        written.add(code(FILE));
        written.add(code("analysis.json"));
        row(lines, labels.get("analysis.report.files"), String.join(", ", written));
    }

    private static void profiles(final ConfigurationProposal proposal, final Labels labels, final List<String> lines) {
        heading(labels.get("analysis.report.profiles"), lines);
        lines.add("| " + labels.get("analysis.report.profile") + " | " + labels.get("analysis.report.score") + " | "
            + labels.get("analysis.report.coverage") + " | " + labels.get("analysis.report.characteristics") + " |");
        lines.add("|---|---|---|---|");
        for (final ProfileAssessment assessment : proposal.assessments()) {
            final String characteristics = assessment.characteristics().stream()
                .map(characteristic -> characteristic(characteristic, labels)).collect(Collectors.joining("<br>"));
            lines.add("| " + cell(assessment.profile()) + " | " + number(assessment.score()) + " | "
                + number(assessment.coverage()) + " | " + characteristics + " |");
        }
        lines.add("");
        final String reason;
        if (proposal.profileForced()) {
            reason = labels.get("analysis.report.reason.given");
        } else if (proposal.status() == AnalysisStatus.COMPLETE) {
            reason = labels.get("analysis.report.reason.complete", number(ProfileSelection.MINIMUM_SCORE),
                number(ProfileSelection.MINIMUM_LEAD));
        } else {
            reason = labels.get("analysis.report.reason.partial", number(ProfileSelection.MINIMUM_SCORE),
                number(ProfileSelection.MINIMUM_LEAD));
        }
        lines.add(labels.get("analysis.report.reason") + ": " + reason);
    }

    private static String characteristic(final ProfileCharacteristic characteristic, final Labels labels) {
        return cell(characteristic.name()) + " (" + (characteristic.mandatory()
            ? labels.get("analysis.report.mandatory") + ", " : "")
            + labels.get(characteristic.fulfilled() ? "analysis.report.fulfilled" : "analysis.report.notFulfilled")
            + ")" + (characteristic.explanation().isEmpty() ? "" : ": " + cell(characteristic.explanation()));
    }

    private static void rules(final ConfigurationProposal proposal, final Labels labels, final List<String> lines) {
        heading(labels.get("analysis.report.rules"), lines);
        if (proposal.rules().isEmpty()) {
            lines.add(labels.get("analysis.report.none"));
            return;
        }
        lines.add("| " + labels.get("analysis.report.id") + " | " + labels.get("analysis.report.pattern") + " | "
            + labels.get("analysis.report.role") + " | " + labels.get("analysis.report.priority") + " | "
            + labels.get("analysis.report.matches") + " | " + labels.get("analysis.report.confidence") + " | "
            + labels.get("analysis.report.evidence") + " |");
        lines.add("|---|---|---|---|---|---|---|");
        for (final RuleProposal rule : proposal.rules()) {
            lines.add("| " + code(rule.id()) + " | " + code(rule.pattern()) + " | " + roles(rule.roles())
                + (rule.query() ? " (query)" : "") + " | " + rule.priority() + " | " + rule.matches().size() + ": "
                + simpleNames(rule.matches()) + " | " + confidence(rule.confidence(), labels) + " | "
                + evidence(rule.evidence()) + " |");
        }
    }

    private static void singles(final ConfigurationProposal proposal, final Labels labels, final List<String> lines) {
        heading(labels.get("analysis.report.singles"), lines);
        if (proposal.classes().isEmpty()) {
            lines.add(labels.get("analysis.report.none"));
            return;
        }
        lines.add("| " + labels.get("analysis.report.class") + " | " + labels.get("analysis.report.role") + " | "
            + labels.get("analysis.report.details") + " | " + labels.get("analysis.report.confidence") + " | "
            + labels.get("analysis.report.evidence") + " |");
        lines.add("|---|---|---|---|---|");
        for (final ClassProposal single : proposal.classes()) {
            lines.add("| " + code(single.type().qualifiedName()) + " | " + roles(single.roles()) + " | "
                + details(single.details()) + " | " + confidence(single.confidence(), labels) + " | "
                + evidence(single.evidence()) + " |");
        }
    }

    private static void structure(final StructureProposal structure, final Labels labels, final List<String> lines) {
        heading(labels.get("analysis.report.scopeAndAdapters"), lines);
        lines.add("- " + labels.get("analysis.report.scope") + ": " + structure.scopePackages().stream()
            .map(AnalysisReportAdapter::code).collect(Collectors.joining(", ")));
        lines.add("- " + labels.get("analysis.report.inherit") + ": " + labels.get(structure.inheritRoleToSubtypes()
            ? "analysis.report.yes" : "analysis.report.no"));
        final AdapterStructure adapters = structure.adapters();
        final List<String> entries = new ArrayList<>();
        if (adapters != null) {
            entry(entries, "apiModelPackage", adapters.apiModelPackage());
            entry(entries, "in.package", adapters.inPackage());
            entry(entries, "out.package", adapters.outPackage());
            entry(entries, "out.portPackage", adapters.portPackage());
            entry(entries, "out.schema.liquibaseChangelogs", adapters.liquibaseChangelogs());
        }
        lines.add("- " + labels.get("analysis.report.adapters") + ": " + (entries.isEmpty()
            ? labels.get("analysis.report.none") : String.join(", ", entries)));
        lines.add("- " + labels.get("analysis.report.ignoredPackages") + ":" + (structure.ignorePackages().isEmpty()
            ? " " + labels.get("analysis.report.none") : ""));
        if (!structure.ignorePackages().isEmpty()) {
            lines.add("");
            lines.add("| " + labels.get("analysis.report.pattern") + " | " + labels.get("analysis.report.types")
                + " | " + labels.get("analysis.report.confidence") + " | " + labels.get("analysis.report.reason")
                + " |");
            lines.add("|---|---|---|---|");
            for (final IgnoreProposal ignored : structure.ignorePackages()) {
                lines.add("| " + code(ignored.pattern()) + " | " + ignored.types() + " | "
                    + confidence(ignored.confidence(), labels) + " | " + cell(ignored.reason()) + " |");
            }
        }
    }

    /**
     * Packages proposed as bounded contexts with their reason, or why none are proposed.
     */
    private static void partitions(final ConfigurationProposal proposal, final Labels labels,
            final List<String> lines) {
        heading(labels.get("analysis.report.partitions"), lines);
        if (proposal.partitions().isEmpty()) {
            lines.add(labels.get("analysis.report.partitionsNone", cell(proposal.partitionNote() == null
                ? labels.get("analysis.report.none") : proposal.partitionNote())));
            return;
        }
        lines.add("| " + labels.get("analysis.report.partitionName") + " | " + labels.get("analysis.report.pattern")
            + " | " + labels.get("analysis.report.reason") + " |");
        lines.add("|---|---|---|");
        proposal.partitions().forEach(partition -> lines.add("| " + cell(partition.name()
            + (partition.common() ? " (shared kernel)" : "")) + " | " + (partition.modules().isEmpty()
                ? code(partition.pattern()) : partition.modules().stream().map(AnalysisReportAdapter::code)
                    .collect(Collectors.joining(", "))) + " | " + cell(partition.reason()) + " |"));
        if (proposal.partitionNote() != null) {
            lines.add("");
            lines.add(cell(proposal.partitionNote()));
        }
    }

    private static void entry(final List<String> entries, final String key, final String value) {
        if (value != null) {
            entries.add(code(key + ": " + value));
        }
    }

    private static void open(final ConfigurationProposal proposal, final Labels labels, final List<String> lines) {
        heading(labels.get("analysis.report.openSection"), lines);
        lines.add(labels.get("analysis.report.openTypes") + ":" + (proposal.open().isEmpty()
            ? " " + labels.get("analysis.report.none") : ""));
        proposal.open().forEach(type -> lines.add("- " + code(type.qualifiedName())));
        lines.add("");
        lines.add(labels.get("analysis.report.findings") + ":" + (proposal.findings().isEmpty()
            ? " " + labels.get("analysis.report.none") : ""));
        for (final Finding finding : proposal.findings()) {
            lines.add("- " + finding.severity() + " " + cell(finding.message()));
        }
    }

    private static void deviations(final AnalysisOutcome outcome, final Labels labels, final List<String> lines) {
        heading(labels.get("analysis.report.deviations"), lines);
        final ComparisonResult comparison = outcome.comparison();
        if (comparison == null) {
            lines.add(labels.get("analysis.report.noComparison", cell(outcome.existingProblem())));
            return;
        }
        lines.add(labels.get("analysis.report.agreement", String.format(Locale.ROOT, "%.1f",
            comparison.agreement() * 100), comparison.matching(), comparison.population()));
        if (!comparison.deviations().isEmpty()) {
            lines.add("");
            lines.add("| " + labels.get("analysis.report.type") + " | " + labels.get("analysis.report.existing")
                + " | " + labels.get("analysis.report.proposed") + " |");
            lines.add("|---|---|---|");
            for (final RoleDeviation deviation : comparison.deviations()) {
                lines.add("| " + code(deviation.type().qualifiedName()) + " | " + compared(deviation.existing()) + " | "
                    + compared(deviation.proposed()) + " |");
            }
        }
        if (!comparison.detailDeviations().isEmpty()) {
            lines.add("");
            lines.add(labels.get("analysis.report.detailDeviations") + ":");
            lines.add("");
            lines.add("| " + labels.get("analysis.report.type") + " | " + labels.get("analysis.report.detail") + " | "
                + labels.get("analysis.report.existing") + " | " + labels.get("analysis.report.proposed") + " |");
            lines.add("|---|---|---|---|");
            for (final DetailDeviation deviation : comparison.detailDeviations()) {
                lines.add("| " + code(deviation.type().qualifiedName()) + " | " + deviation.detail() + " | "
                    + cell(deviation.existing()) + " | " + cell(deviation.proposed()) + " |");
            }
        }
    }

    private static String compared(final de.kimmlingen.dddlens.domain.analysis.ComparedRoles roles) {
        return cell(roles.describe()) + (roles.source().isEmpty() ? "" : " (" + cell(roles.source()) + ")");
    }

    private static void nextSteps(final AnalysisOutcome outcome, final Labels labels, final List<String> lines) {
        heading(labels.get("analysis.report.nextSteps"), lines);
        lines.add("- " + labels.get("analysis.report.next.check"));
        if (!outcome.writingUseCaseFound()) {
            lines.add("- " + labels.get("analysis.report.next.allUseCases"));
        }
        lines.add("- " + labels.get("analysis.report.next.topics"));
        lines.add("- " + labels.get("analysis.report.next.groups"));
        lines.add("- " + labels.get("analysis.report.next.output"));
        lines.add("- " + labels.get("analysis.report.next.relations"));
    }

    private static String details(final RoleDetails details) {
        final List<String> parts = new ArrayList<>();
        if (details.identityField() != null) {
            parts.add("identity: " + details.identityField());
        }
        if (details.identityOf() != null) {
            parts.add("identityOf: " + details.identityOf().simpleName());
        }
        if (details.aggregate() != null) {
            parts.add("aggregate: " + details.aggregate().simpleName());
        }
        if (details.query()) {
            parts.add("query");
        }
        if (!details.projectionOf().isEmpty()) {
            parts.add("projectionOf: " + simpleNames(details.projectionOf()));
        }
        return parts.isEmpty() ? "" : code(String.join(", ", parts));
    }

    private static String roles(final List<Role> roles) {
        return roles.isEmpty() ? "IGNORE" : roles.stream().map(Role::name).collect(Collectors.joining(", "));
    }

    private static String confidence(final Confidence confidence, final Labels labels) {
        return confidence.label() + (confidence == Confidence.LOW ? " (" + labels.get("analysis.report.uncertain")
            + ")" : "");
    }

    private static String evidence(final List<Evidence> evidence) {
        return evidence.stream().map(sign -> cell(sign.describe())).collect(Collectors.joining("; "));
    }

    private static String simpleNames(final Collection<TypeRef> types) {
        return types.stream().map(TypeRef::simpleName).collect(Collectors.joining(", "));
    }

    private static void heading(final String title, final List<String> lines) {
        lines.add("");
        lines.add("## " + title);
        lines.add("");
    }

    private static void row(final List<String> lines, final String label, final String value) {
        lines.add("| " + label + " | " + (value == null || value.isBlank() ? "–" : value) + " |");
    }

    private static String join(final String separator, final String... parts) {
        final List<String> present = new ArrayList<>();
        for (final String part : parts) {
            if (part != null && !part.isBlank()) {
                present.add(part);
            }
        }
        return String.join(separator, present);
    }

    private static String number(final double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String code(final String text) {
        return "`" + text.replace("`", "'").replace("|", "\\|") + "`";
    }

    private static String cell(final String text) {
        return text == null ? "" : text.replace("|", "\\|").replace("\n", " ");
    }
}
