package de.kimmlingen.dddlens.adapter.out.output.export.json;

import de.kimmlingen.dddlens.application.analysis.port.out.AnalysisExportPort;
import de.kimmlingen.dddlens.application.comparison.port.out.DiffExportPort;
import de.kimmlingen.dddlens.application.comparison.port.out.ModelExportReaderPort;
import de.kimmlingen.dddlens.application.comparison.port.out.SystemExportReaderPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelExportPort;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemExportPort;
import de.kimmlingen.dddlens.spi.ExportExtension;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionContext;
import de.kimmlingen.dddlens.spi.ExtensionKind;

/**
 * The exports of dddlens as versioned JSON documents.
 */
public class JsonExportExtension implements ExportExtension {

    /** Identifier of the format. */
    public static final String ID = "json";

    private ExtensionContext context;

    /**
     * Creates the extension; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public JsonExportExtension() {
        // nothing to prepare
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void initialise(final ExtensionContext extensions) {
        this.context = extensions;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return Extension.builtIn(ID, ExtensionKind.EXPORT);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ModelExportPort modelExport() {
        return context == null ? new ModelExportAdapter() : new ModelExportAdapter(context::extensionsFound);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ModelExportReaderPort modelReader() {
        return new ModelExportReaderAdapter();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public SystemExportPort systemExport() {
        return new SystemExportAdapter();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public SystemExportReaderPort systemReader() {
        return new SystemExportReaderAdapter();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public AnalysisExportPort analysisExport() {
        return new AnalysisExportAdapter();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public DiffExportPort diffExport() {
        return new DiffExportAdapter();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public RunRecordPort runRecord() {
        return new RunRecordAdapter();
    }
}
