package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import java.util.Set;

/**
 * File and folder names of the outputs. The scheme {@code default} uses English names; {@code legacy-de} keeps the
 * German names of earlier tooling so that existing links stay valid.
 *
 * @param legacy       {@code true} for the scheme {@code legacy-de}
 * @param overviewName base name of the overview diagram
 * @param reportName   file name of the assignment report, {@code null} for the default of the scheme
 */
public record DiagramNaming(boolean legacy, String overviewName, String reportName) {

    /** Scheme name of the German legacy names. */
    public static final String LEGACY_DE = "legacy-de";

    private static final String MODEL_EXPORT = "model.json";

    private static final String MODEL_EXPORT_LEGACY = "modell.json";

    /** File name of the overview page in the browser. */
    public static final String INDEX = "index.html";

    /**
     * Creates the naming of a configuration.
     *
     * @param output output options
     * @return the naming
     */
    public static DiagramNaming of(final DddlensConfiguration.OutputConfig output) {
        return new DiagramNaming(LEGACY_DE.equals(output.fileNames()), output.overviewName(), output.reportName());
    }

    /**
     * Returns the identifier (base file name) of a diagram.
     *
     * @param kind kind of diagram
     * @param name name of the focus (aggregate, topic, adapter, group, service); ignored for overviews
     * @return the identifier
     */
    public String id(final DiagramKind kind, final String name) {
        return switch (kind) {
            case DOMAIN_OVERVIEW, DOMAIN_AREAS -> overviewName;
            // the domain picture is the overview, unless an overview of its areas takes that place
            case DOMAIN_MODEL -> name == null ? overviewName : overviewName + "-" + name;
            case DOMAIN_AGGREGATE -> (legacy ? "aggregat-" : "aggregate-") + name;
            case DOMAIN_TOPIC -> (legacy ? "thema-" : "topic-") + name;
            case DOMAIN_PARTITION -> name;
            case DOMAIN_AREA -> (legacy ? "bereich-" : "area-") + name;
            case ADAPTER_IN_OVERVIEW -> "adapter-in-" + overview();
            case ADAPTER_IN_DETAIL -> "adapter-in-" + name;
            case ADAPTER_OUT_OVERVIEW -> "adapter-out-" + overview();
            case ADAPTER_OUT_DETAIL -> "adapter-out-" + name;
            case SEQUENCE -> (legacy ? "sequenz-" : "sequence-") + name;
            case USE_CASE -> (legacy ? "anwendungsfall-" : "use-case-") + name;
            case MODULES -> legacy ? "module" : "modules";
        };
    }

    /**
     * Returns the key of the label of the section a kind of diagram belongs to, on the overview and on the diagram
     * page.
     *
     * @param kind kind of diagram
     * @return the key, e.g. {@code section.domain}
     */
    public static String sectionKey(final DiagramKind kind) {
        return switch (kind) {
            case ADAPTER_IN_OVERVIEW, ADAPTER_IN_DETAIL -> "section.adapterIn";
            case ADAPTER_OUT_OVERVIEW, ADAPTER_OUT_DETAIL -> "section.adapterOut";
            case SEQUENCE -> "section.sequences";
            case USE_CASE -> "section.useCases";
            case MODULES -> "section.modules";
            default -> "section.domain";
        };
    }

    /**
     * Returns the folder of a kind of diagram.
     *
     * @param kind kind of diagram
     * @return the folder name
     */
    public String folder(final DiagramKind kind) {
        return switch (kind) {
            case DOMAIN_OVERVIEW, DOMAIN_AGGREGATE, DOMAIN_TOPIC, DOMAIN_PARTITION, DOMAIN_MODEL, DOMAIN_AREA,
                DOMAIN_AREAS -> legacy ? "domaene" : "domain";
            case ADAPTER_IN_OVERVIEW, ADAPTER_IN_DETAIL -> "adapter-in";
            case ADAPTER_OUT_OVERVIEW, ADAPTER_OUT_DETAIL -> "adapter-out";
            case SEQUENCE -> legacy ? "sequenzen" : "sequences";
            case USE_CASE -> legacy ? "anwendungsfaelle" : "use-cases";
            case MODULES -> legacy ? "module" : "modules";
        };
    }

    /**
     * Returns the file name of the assignment report.
     *
     * @return the file name
     */
    public String reportFile() {
        if (reportName != null && !reportName.isBlank()) {
            return reportName;
        }
        return legacy ? "rollenbericht.md" : "report.md";
    }

    /**
     * Returns the file name of the architecture page as HTML in the output folder of an application.
     *
     * @return the file name
     */
    public String architecturePageFile() {
        return legacy ? "architektur.html" : "architecture.html";
    }

    /**
     * Returns the file name of the machine-readable model export.
     *
     * @return the file name
     */
    public String modelExportFile() {
        return legacy ? MODEL_EXPORT_LEGACY : MODEL_EXPORT;
    }

    /**
     * Returns the file name of the assignment report as HTML page: the name of the report with {@code .html}.
     *
     * @return the file name
     */
    public String reportPageFile() {
        final String report = reportFile();
        final int dot = report.lastIndexOf('.');
        return (dot > 0 ? report.substring(0, dot) : report) + ".html";
    }

    /**
     * Returns the file names the model export has in any naming scheme, to remove exports of earlier runs.
     *
     * @return the file names
     */
    public static Set<String> modelExportFileNames() {
        return Set.of(MODEL_EXPORT, MODEL_EXPORT_LEGACY);
    }

    private String overview() {
        return legacy ? "uebersicht" : "overview";
    }
}
