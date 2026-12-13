package de.kimmlingen.dddlens.application.analysis.model;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.analysis.PartitionProposal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A configuration to be written together with its comments. Rules and single assignments are written in the order
 * of the configuration.
 *
 * @param configuration   the configuration
 * @param header          comment lines at the top of the file, without {@code #}
 * @param ruleSections    rule identifier to the title of the section that starts with this rule
 * @param classSections   class name to the title of the section that starts with this single assignment
 * @param ruleComments    rule identifier to its comment
 * @param classComments   class name to its comment
 * @param ignoreComments  ignored package pattern to its comment
 * @param partitions      packages proposed as bounded contexts, written with their reason as comment; empty for none
 * @param commented       lines written as comments at the end, e.g. a proposal for {@code processes.workers}; empty
 *                        for none
 */
public record ConfigurationDraft(DddlensConfiguration configuration, List<String> header,
        Map<String, String> ruleSections, Map<String, String> classSections, Map<String, String> ruleComments,
        Map<String, String> classComments, Map<String, String> ignoreComments, List<PartitionProposal> partitions,
        List<String> commented) {

    /**
     * Validates the draft and copies its content.
     *
     * @param configuration  not {@code null}
     * @param header         {@code null} becomes empty
     * @param ruleSections   {@code null} becomes empty
     * @param classSections  {@code null} becomes empty
     * @param ruleComments   {@code null} becomes empty
     * @param classComments  {@code null} becomes empty
     * @param ignoreComments {@code null} becomes empty
     * @param partitions     {@code null} becomes empty
     * @param commented      {@code null} becomes empty
     */
    public ConfigurationDraft {
        Objects.requireNonNull(configuration, "configuration");
        header = header == null ? List.of() : List.copyOf(header);
        ruleSections = copy(ruleSections);
        classSections = copy(classSections);
        ruleComments = copy(ruleComments);
        classComments = copy(classComments);
        ignoreComments = copy(ignoreComments);
        partitions = partitions == null ? List.of() : List.copyOf(partitions);
        commented = commented == null ? List.of() : List.copyOf(commented);
    }

    /**
     * Creates a draft without lines written as comments at the end.
     *
     * @param configuration  not {@code null}
     * @param header         {@code null} becomes empty
     * @param ruleSections   {@code null} becomes empty
     * @param classSections  {@code null} becomes empty
     * @param ruleComments   {@code null} becomes empty
     * @param classComments  {@code null} becomes empty
     * @param ignoreComments {@code null} becomes empty
     * @param partitions     {@code null} becomes empty
     */
    public ConfigurationDraft(final DddlensConfiguration configuration, final List<String> header,
            final Map<String, String> ruleSections, final Map<String, String> classSections,
            final Map<String, String> ruleComments, final Map<String, String> classComments,
            final Map<String, String> ignoreComments, final List<PartitionProposal> partitions) {
        this(configuration, header, ruleSections, classSections, ruleComments, classComments, ignoreComments,
            partitions, null);
    }

    /**
     * Returns this draft with lines written as comments at the end.
     *
     * @param lines the lines, without {@code #}
     * @return the draft
     */
    public ConfigurationDraft withCommented(final List<String> lines) {
        return new ConfigurationDraft(configuration, header, ruleSections, classSections, ruleComments, classComments,
            ignoreComments, partitions, lines);
    }

    /**
     * Creates a draft without proposed bounded contexts.
     *
     * @param configuration  not {@code null}
     * @param header         {@code null} becomes empty
     * @param ruleSections   {@code null} becomes empty
     * @param classSections  {@code null} becomes empty
     * @param ruleComments   {@code null} becomes empty
     * @param classComments  {@code null} becomes empty
     * @param ignoreComments {@code null} becomes empty
     */
    public ConfigurationDraft(final DddlensConfiguration configuration, final List<String> header,
            final Map<String, String> ruleSections, final Map<String, String> classSections,
            final Map<String, String> ruleComments, final Map<String, String> classComments,
            final Map<String, String> ignoreComments) {
        this(configuration, header, ruleSections, classSections, ruleComments, classComments, ignoreComments,
            (List<PartitionProposal>) null);
    }

    /**
     * A draft without comments.
     *
     * @param configuration the configuration
     * @return the draft
     */
    public static ConfigurationDraft of(final DddlensConfiguration configuration) {
        return new ConfigurationDraft(configuration, null, null, null, null, null, null, (List<PartitionProposal>) null);
    }

    private static Map<String, String> copy(final Map<String, String> map) {
        return map == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }
}
