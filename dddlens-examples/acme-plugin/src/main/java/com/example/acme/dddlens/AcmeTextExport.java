package com.example.acme.dddlens;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelExportPort;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.spi.ExportExtension;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.SpiVersion;
import java.util.ArrayList;
import java.util.List;

/**
 * A further export format: the types of the model and their roles as lines of text in {@code model.acme.txt}.
 */
public class AcmeTextExport implements ExportExtension {

    /** Identifier of the format. */
    public static final String ID = "acme-text";

    /** Name of the file the export writes. */
    public static final String FILE = "model.acme.txt";

    /**
     * Creates the extension; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public AcmeTextExport() {
        // nothing to prepare
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return new Extension(ID, ExtensionKind.EXPORT, "1.0.0", SpiVersion.CURRENT, null);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ModelExportPort modelExport() {
        return AcmeTextExport::export;
    }

    private static Document export(final ArchitectureModel model, final RenderingEnvironment environment) {
        final List<String> lines = new ArrayList<>();
        lines.add("# acme export of " + environment.configuration().basePackage());
        model.roles().forEach((type, roles) -> roles.dddRole().ifPresent(role -> lines.add(type.qualifiedName() + " "
            + role.effective().role())));
        model.adapters().inbound().forEach(adapter -> adapter.endpoints().stream()
            .filter(operation -> operation.http() != null)
            .forEach(operation -> lines.add("endpoint " + operation.http().method() + " " + operation.http().path())));
        return new Document(FILE, String.join("\n", lines) + "\n");
    }
}
