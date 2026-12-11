package de.kimmlingen.dddlens.spi;

import de.kimmlingen.dddlens.application.analysis.port.out.AnalysisExportPort;
import de.kimmlingen.dddlens.application.comparison.port.out.DiffExportPort;
import de.kimmlingen.dddlens.application.comparison.port.out.ModelExportReaderPort;
import de.kimmlingen.dddlens.application.comparison.port.out.SystemExportReaderPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelExportPort;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemExportPort;

/**
 * Writes and reads the exports of dddlens in one format: the model of an application, the system, the analysis, the
 * comparison and the record of a run. The format {@code json} of dddlens offers all of them and is the one the
 * comparisons read back; a further format offers at least the export of the model, which every run then writes in
 * addition. A format that does not offer an export returns {@code null} for it.
 */
public interface ExportExtension extends DddlensExtension {

    /**
     * Writes the model of an application.
     *
     * @return the port
     */
    ModelExportPort modelExport();

    /**
     * Reads an exported model of an application back.
     *
     * @return the port; {@code null} if the format offers none
     */
    default ModelExportReaderPort modelReader() {
        return null;
    }

    /**
     * Writes the system of a workspace.
     *
     * @return the port; {@code null} if the format offers none
     */
    default SystemExportPort systemExport() {
        return null;
    }

    /**
     * Reads an exported system back.
     *
     * @return the port; {@code null} if the format offers none
     */
    default SystemExportReaderPort systemReader() {
        return null;
    }

    /**
     * Writes the result of an analysis.
     *
     * @return the port; {@code null} if the format offers none
     */
    default AnalysisExportPort analysisExport() {
        return null;
    }

    /**
     * Writes the result of a comparison.
     *
     * @return the port; {@code null} if the format offers none
     */
    default DiffExportPort diffExport() {
        return null;
    }

    /**
     * Writes and reads the record of a workspace run.
     *
     * @return the port; {@code null} if the format offers none
     */
    default RunRecordPort runRecord() {
        return null;
    }
}
