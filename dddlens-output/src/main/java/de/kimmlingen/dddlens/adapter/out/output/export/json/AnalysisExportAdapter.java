package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.application.analysis.port.out.AnalysisExportPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.domain.analysis.AdapterStructure;
import de.kimmlingen.dddlens.domain.analysis.ClassProposal;
import de.kimmlingen.dddlens.domain.analysis.ComparedRoles;
import de.kimmlingen.dddlens.domain.analysis.ComparisonResult;
import de.kimmlingen.dddlens.domain.analysis.ConfigurationProposal;
import de.kimmlingen.dddlens.domain.analysis.DetailDeviation;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.IgnoreProposal;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileCharacteristic;
import de.kimmlingen.dddlens.domain.analysis.RoleDeviation;
import de.kimmlingen.dddlens.domain.analysis.RuleProposal;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes the result of an analysis as JSON document {@code analysis.json} (format version 1): independent of the
 * language, lists sorted, qualified type names, paths relative to the folder of the analysis, numbers with at most
 * three decimals. Readers ignore unknown fields; an incompatible change raises the format version.
 */
public class AnalysisExportAdapter implements AnalysisExportPort {

    /** Version of the format; it rises only with incompatible changes. */
    public static final int FORMAT_VERSION = 1;

    private static final String LINE_FEED = "\n";

    private static final String ROLES = "roles";

    private static final String EVIDENCE = "evidence";

    private static final String CONFIDENCE = "confidence";

    private final ObjectWriter writer;

    /**
     * Creates the adapter.
     */
    public AnalysisExportAdapter() {
        final DefaultIndenter indenter = new DefaultIndenter("  ", LINE_FEED);
        final DefaultPrettyPrinter printer = new DefaultPrettyPrinter()
            .withSeparators(Separators.createDefaultInstance()
                .withObjectFieldValueSpacing(Separators.Spacing.AFTER)
                .withObjectEmptySeparator("")
                .withArrayEmptySeparator(""));
        printer.indentObjectsWith(indenter);
        printer.indentArraysWith(indenter);
        this.writer = new ObjectMapper().enable(JsonGenerator.Feature.WRITE_BIGDECIMAL_AS_PLAIN).writer(printer);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document export(final AnalysisOutcome outcome) {
        final ConfigurationProposal proposal = outcome.proposal();
        final Provenance provenance = outcome.provenance();
        final Map<String, Object> document = new LinkedHashMap<>();
        document.put("formatVersion", FORMAT_VERSION);
        document.put("generator", map("name", "dddlens", "version", provenance.dddlensVersion()));
        document.put("application", map("name", provenance.applicationName(), "version",
            provenance.applicationVersion()));
        final BasisExport basis = BasisExport.of(outcome.basis());
        if (basis != null) {
            document.put("basis", basis);
        }
        document.put("status", proposal.status().label());
        document.put("basePackage", proposal.basePackage());
        document.put("profile", map("selected", proposal.selectedProfile(), "forced", proposal.profileForced()));
        document.put("profiles", proposal.assessments().stream().map(AnalysisExportAdapter::profile).toList());
        document.put("structure", structure(proposal.structure()));
        if (!proposal.partitions().isEmpty()) {
            document.put("partitions", proposal.partitions().stream().map(partition -> {
                final Map<String, Object> entry = partition.modules().isEmpty()
                    ? map("name", partition.name(), "pattern", partition.pattern())
                    : map("name", partition.name(), "modules", partition.modules());
                if (partition.common()) {
                    entry.put("common", true);
                }
                entry.put("reason", partition.reason());
                return entry;
            }).toList());
        }
        document.put("rules", proposal.rules().stream().map(AnalysisExportAdapter::rule).toList());
        document.put("classes", proposal.classes().stream().map(AnalysisExportAdapter::single).toList());
        document.put("open", names(proposal.open()));
        document.put("typesInScope", proposal.scopeTypeCount());
        document.put("codeRoles", proposal.codeRoleCount());
        document.put("findings", proposal.findings().stream().map(AnalysisExportAdapter::finding).toList());
        document.put("files", map("configuration", outcome.configurationFile(), "proposal", outcome.proposalFile()));
        document.put("existingProblem", outcome.existingProblem());
        document.put("comparison", outcome.comparison() == null ? null : comparison(outcome.comparison()));
        try {
            return new Document(FILE, writer.writeValueAsString(document) + LINE_FEED);
        } catch (final JsonProcessingException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write " + FILE + ": "
                + e.getMessage(), e);
        }
    }

    private static Map<String, Object> profile(final ProfileAssessment assessment) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", assessment.profile());
        result.put("score", number(assessment.score()));
        result.put("coverage", number(assessment.coverage()));
        result.put("characteristics", assessment.characteristics().stream()
            .map(AnalysisExportAdapter::characteristic).toList());
        return result;
    }

    private static Map<String, Object> characteristic(final ProfileCharacteristic characteristic) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", characteristic.name());
        result.put("mandatory", characteristic.mandatory());
        result.put("fulfilled", characteristic.fulfilled());
        result.put("explanation", characteristic.explanation());
        return result;
    }

    private static Map<String, Object> structure(final StructureProposal structure) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("scopePackages", structure.scopePackages());
        result.put("ignorePackages", structure.ignorePackages().stream().map(AnalysisExportAdapter::ignored)
            .toList());
        result.put("inheritRoleToSubtypes", structure.inheritRoleToSubtypes());
        final AdapterStructure adapters = structure.adapters();
        if (adapters == null) {
            result.put("adapters", null);
        } else {
            final Map<String, Object> section = new LinkedHashMap<>();
            section.put("apiModelPackage", adapters.apiModelPackage());
            section.put("inPackage", adapters.inPackage());
            section.put("outPackage", adapters.outPackage());
            section.put("portPackage", adapters.portPackage());
            section.put("liquibaseChangelogs", adapters.liquibaseChangelogs());
            result.put("adapters", section);
        }
        return result;
    }

    private static Map<String, Object> ignored(final IgnoreProposal ignored) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("pattern", ignored.pattern());
        result.put("types", ignored.types());
        result.put(CONFIDENCE, ignored.confidence().label());
        result.put("reason", ignored.reason());
        return result;
    }

    private static Map<String, Object> rule(final RuleProposal rule) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", rule.id());
        result.put("package", rule.packagePattern());
        result.put("kind", rule.kind() == null ? null : rule.kind().name().toLowerCase(Locale.ROOT));
        result.put("nameSuffix", rule.nameSuffix());
        result.put("supertype", rule.supertype() == null ? null : rule.supertype().qualifiedName());
        result.put(ROLES, roles(rule.roles()));
        result.put("query", rule.query());
        result.put("priority", rule.priority());
        result.put(CONFIDENCE, rule.confidence().label());
        result.put("matches", names(rule.matches()));
        result.put(EVIDENCE, rule.evidence().stream().map(AnalysisExportAdapter::evidence).toList());
        return result;
    }

    private static Map<String, Object> single(final ClassProposal single) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("class", single.type().qualifiedName());
        result.put(ROLES, roles(single.roles()));
        result.put("details", details(single.details()));
        result.put(CONFIDENCE, single.confidence().label());
        result.put(EVIDENCE, single.evidence().stream().map(AnalysisExportAdapter::evidence).toList());
        return result;
    }

    private static Map<String, Object> details(final RoleDetails details) {
        final Map<String, Object> result = new LinkedHashMap<>();
        putIfPresent(result, "identity", details.identityField());
        putIfPresent(result, "identityOf", details.identityOf() == null ? null : details.identityOf().qualifiedName());
        putIfPresent(result, "aggregate", details.aggregate() == null ? null : details.aggregate().qualifiedName());
        if (details.query()) {
            result.put("query", true);
        }
        if (!details.projectionOf().isEmpty()) {
            result.put("projectionOf", names(details.projectionOf()));
        }
        return result;
    }

    private static Map<String, Object> evidence(final Evidence evidence) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", evidence.kind().name());
        result.put("value", evidence.value());
        if (!evidence.detail().isEmpty()) {
            result.put("detail", evidence.detail());
        }
        return result;
    }

    private static Map<String, Object> finding(final Finding finding) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("code", finding.category().code());
        result.put("severity", finding.severity().name());
        result.put("type", finding.type() == null ? null : finding.type().qualifiedName());
        result.put("arguments", finding.arguments());
        return result;
    }

    private static Map<String, Object> comparison(final ComparisonResult comparison) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("population", comparison.population());
        result.put("matching", comparison.matching());
        result.put("agreement", number(comparison.agreement()));
        result.put("deviations", comparison.deviations().stream().map(AnalysisExportAdapter::deviation).toList());
        result.put("detailDeviations", comparison.detailDeviations().stream()
            .map(AnalysisExportAdapter::detailDeviation).toList());
        return result;
    }

    private static Map<String, Object> deviation(final RoleDeviation deviation) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", deviation.type().qualifiedName());
        result.put("existing", compared(deviation.existing()));
        result.put("proposed", compared(deviation.proposed()));
        return result;
    }

    private static Map<String, Object> compared(final ComparedRoles roles) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("state", roles.state().name().toLowerCase(Locale.ROOT));
        result.put(ROLES, roles(roles.roles()));
        result.put("source", roles.source());
        return result;
    }

    private static Map<String, Object> detailDeviation(final DetailDeviation deviation) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("type", deviation.type().qualifiedName());
        result.put("detail", deviation.detail());
        result.put("existing", deviation.existing());
        result.put("proposed", deviation.proposed());
        return result;
    }

    private static List<String> roles(final List<Role> roles) {
        return roles.stream().map(Role::name).toList();
    }

    private static List<String> names(final java.util.Collection<TypeRef> types) {
        return types.stream().map(TypeRef::qualifiedName).sorted().toList();
    }

    private static BigDecimal number(final double value) {
        final BigDecimal rounded = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros();
        return rounded.scale() < 0 ? rounded.setScale(0, RoundingMode.UNNECESSARY) : rounded;
    }

    private static void putIfPresent(final Map<String, Object> map, final String key, final Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }

    private static Map<String, Object> map(final String key1, final Object value1, final String key2,
            final Object value2) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put(key1, value1);
        result.put(key2, value2);
        return result;
    }
}
