package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Proposed configuration of one application with everything the report needs to justify it.
 *
 * @param basePackage     base package of the application
 * @param selectedProfile name of the profile the proposal follows
 * @param profileForced   {@code true} if the user gave the profile
 * @param assessments     assessments of all profiles, best first
 * @param structure       scope, heuristics and adapter section
 * @param rules           pattern rules, by section and identifier
 * @param classes         single assignments, by type
 * @param open            types in scope without a role after the self-check
 * @param codeRoleCount   number of types in scope whose role comes from the code
 * @param scopeTypeCount  number of types in scope
 * @param findings        findings of the self-check, sorted
 * @param status          whether the proposal is complete or partial
 * @param partitions      packages proposed as bounded contexts, sorted by name; empty if none are proposed
 * @param partitionNote   why no bounded contexts are proposed, or how the declared ones differ from the proposal;
 *                        {@code null} if there is nothing to say
 */
public record ConfigurationProposal(String basePackage, String selectedProfile, boolean profileForced,
        List<ProfileAssessment> assessments, StructureProposal structure, List<RuleProposal> rules,
        List<ClassProposal> classes, SortedSet<TypeRef> open, int codeRoleCount, int scopeTypeCount,
        List<Finding> findings, AnalysisStatus status, List<PartitionProposal> partitions, String partitionNote) {

    /** Order of the rules in the file and in the report: by section, then by identifier. */
    public static final Comparator<RuleProposal> RULE_ORDER = Comparator.comparing(RuleProposal::section)
        .thenComparing(RuleProposal::id);

    /**
     * Validates the proposal and sorts its lists.
     *
     * @param basePackage     not blank
     * @param selectedProfile not blank
     * @param profileForced   any
     * @param assessments     {@code null} becomes empty
     * @param structure       not {@code null}
     * @param rules           {@code null} becomes empty; identifiers unique
     * @param classes         {@code null} becomes empty
     * @param open            {@code null} becomes empty
     * @param codeRoleCount   not negative
     * @param scopeTypeCount  not negative
     * @param findings        {@code null} becomes empty
     * @param status          not {@code null}
     * @param partitions      {@code null} becomes empty
     * @param partitionNote   note or {@code null}
     */
    public ConfigurationProposal {
        partitions = partitions == null ? List.of()
            : partitions.stream().sorted(Comparator.comparing(PartitionProposal::name)).toList();
        Objects.requireNonNull(basePackage, "basePackage");
        Objects.requireNonNull(selectedProfile, "selectedProfile");
        Objects.requireNonNull(structure, "structure");
        Objects.requireNonNull(status, "status");
        if (codeRoleCount < 0 || scopeTypeCount < 0) {
            throw new IllegalArgumentException("counts must not be negative");
        }
        assessments = assessments == null ? List.of()
            : assessments.stream().sorted(ProfileAssessment.RANKING).toList();
        rules = rules == null ? List.of() : rules.stream().sorted(RULE_ORDER).toList();
        if (rules.stream().map(RuleProposal::id).distinct().count() != rules.size()) {
            throw new IllegalArgumentException("rule identifiers must be unique");
        }
        classes = classes == null ? List.of()
            : classes.stream().sorted(Comparator.comparing(ClassProposal::type)).toList();
        open = Collections.unmodifiableSortedSet(open == null ? new TreeSet<>() : new TreeSet<>(open));
        findings = findings == null ? List.of() : findings.stream().sorted().toList();
    }

    /**
     * Copies the proposal with the result of the self-check.
     *
     * @param newOpen     types in scope without a role
     * @param newFindings findings of the self-check
     * @param newScopeTypeCount number of types in scope
     * @param newCodeRoleCount  number of types in scope with a role from the code
     * @return the copy
     */
    public ConfigurationProposal withSelfCheck(final SortedSet<TypeRef> newOpen, final List<Finding> newFindings,
            final int newScopeTypeCount, final int newCodeRoleCount) {
        return new ConfigurationProposal(basePackage, selectedProfile, profileForced, assessments, structure, rules,
            classes, newOpen, newCodeRoleCount, newScopeTypeCount, newFindings, status, partitions, partitionNote);
    }

    /**
     * Creates a proposal without bounded contexts.
     *
     * @param basePackage     not blank
     * @param selectedProfile not blank
     * @param profileForced   any
     * @param assessments     {@code null} becomes empty
     * @param structure       not {@code null}
     * @param rules           {@code null} becomes empty; identifiers unique
     * @param classes         {@code null} becomes empty
     * @param open            {@code null} becomes empty
     * @param codeRoleCount   not negative
     * @param scopeTypeCount  not negative
     * @param findings        {@code null} becomes empty
     * @param status          not {@code null}
     */
    public ConfigurationProposal(final String basePackage, final String selectedProfile, final boolean profileForced,
            final List<ProfileAssessment> assessments, final StructureProposal structure,
            final List<RuleProposal> rules, final List<ClassProposal> classes, final SortedSet<TypeRef> open,
            final int codeRoleCount, final int scopeTypeCount, final List<Finding> findings,
            final AnalysisStatus status) {
        this(basePackage, selectedProfile, profileForced, assessments, structure, rules, classes, open, codeRoleCount,
            scopeTypeCount, findings, status, null, null);
    }

    /**
     * Copies the proposal with the proposed bounded contexts.
     *
     * @param newPartitions proposed bounded contexts
     * @param note          note or {@code null}
     * @return the copy
     */
    public ConfigurationProposal withPartitions(final List<PartitionProposal> newPartitions, final String note) {
        return new ConfigurationProposal(basePackage, selectedProfile, profileForced, assessments, structure, rules,
            classes, open, codeRoleCount, scopeTypeCount, findings, status, newPartitions, note);
    }

    /**
     * The assessment of the selected profile.
     *
     * @return the assessment, empty if the profile was not assessed
     */
    public java.util.Optional<ProfileAssessment> selectedAssessment() {
        return assessments.stream().filter(assessment -> assessment.profile().equals(selectedProfile)).findFirst();
    }
}
