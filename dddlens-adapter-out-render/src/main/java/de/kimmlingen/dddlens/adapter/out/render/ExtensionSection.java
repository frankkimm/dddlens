package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionInfo;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionOrigin;
import de.kimmlingen.dddlens.application.service.Labels;
import java.util.ArrayList;
import java.util.List;

/**
 * Section of the report that names the extensions of the run when they differ from those shipped with dddlens:
 * extensions of the user and switched off ones. Empty otherwise, so that the reports of ordinary runs stay as they
 * were.
 */
public final class ExtensionSection {

    private ExtensionSection() {
    }

    /**
     * Renders the section.
     *
     * @param extensions the extensions of the run
     * @param labels     labels in the language of the report
     * @return Markdown lines, starting with the heading; empty if all extensions are shipped and enabled
     */
    public static List<String> lines(final List<ExtensionInfo> extensions, final Labels labels) {
        final List<ExtensionInfo> notable = extensions.stream()
            .filter(extension -> extension.origin() != ExtensionOrigin.BUILT_IN || !extension.enabled()).toList();
        final List<String> out = new ArrayList<>();
        if (notable.isEmpty()) {
            return out;
        }
        out.add("## " + labels.get("extensions.title"));
        out.add("");
        out.add("| " + labels.get("extensions.id") + " | " + labels.get("extensions.kind") + " | "
            + labels.get("extensions.version") + " | " + labels.get("extensions.origin") + " | "
            + labels.get("extensions.state") + " |");
        out.add("|---|---|---|---|---|");
        for (final ExtensionInfo extension : notable) {
            out.add("| `" + extension.id() + "` | " + extension.kind() + " | " + extension.version() + " | "
                + extension.origin().label() + (extension.source().isEmpty() ? "" : " `" + extension.source() + "`")
                + " | " + labels.get(extension.enabled() ? "extensions.enabled" : "extensions.disabled") + " |");
        }
        return out;
    }
}
