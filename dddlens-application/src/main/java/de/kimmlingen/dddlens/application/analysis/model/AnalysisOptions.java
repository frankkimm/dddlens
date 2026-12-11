package de.kimmlingen.dddlens.application.analysis.model;

/**
 * Options of the analysis of an application.
 *
 * @param profile     name of the architecture profile to use, {@code null} to choose by score
 * @param basePackage base package of the application, {@code null} to determine it
 * @param language    language of report and comments, {@code en} or {@code de}
 */
public record AnalysisOptions(String profile, String basePackage, String language) {

    /** Profile and base package from the analysis, English texts. */
    public static final AnalysisOptions DEFAULT = new AnalysisOptions(null, null, null);

    /**
     * Normalises the options: blank values become {@code null}, the language {@code en} unless it is {@code de}.
     *
     * @param profile     any
     * @param basePackage any
     * @param language    any
     */
    public AnalysisOptions {
        profile = blankToNull(profile);
        basePackage = blankToNull(basePackage);
        language = "de".equalsIgnoreCase(blankToNull(language)) ? "de" : "en";
    }

    /**
     * Copies the options with another base package.
     *
     * @param newBasePackage the base package, {@code null} to determine it
     * @return the copy
     */
    public AnalysisOptions withBasePackage(final String newBasePackage) {
        return new AnalysisOptions(profile, newBasePackage, language);
    }

    private static String blankToNull(final String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
