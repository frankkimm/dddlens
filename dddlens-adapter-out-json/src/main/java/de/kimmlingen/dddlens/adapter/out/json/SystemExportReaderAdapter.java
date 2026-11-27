package de.kimmlingen.dddlens.adapter.out.json;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.application.port.out.SystemExportReaderPort;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ConceptLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ContextLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.InterfaceLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;

import static de.kimmlingen.dddlens.adapter.out.json.JsonTree.list;
import static de.kimmlingen.dddlens.adapter.out.json.JsonTree.text;
import static de.kimmlingen.dddlens.adapter.out.json.JsonTree.texts;

/**
 * Reads the export of a system overview ({@code system.json}) as written by {@link SystemExportAdapter}; unknown fields
 * are ignored.
 */
public class SystemExportReaderAdapter implements SystemExportReaderPort {

    /**
     * Creates the adapter.
     */
    public SystemExportReaderAdapter() {
        // stateless
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ExportedSystem read(final String json, final String label) {
        final JsonNode root = JsonTree.parse(json, label, SystemExportAdapter.FORMAT_VERSION);
        return new ExportedSystem(label, root.path("formatVersion").asInt(),
            list(root, "participants", SystemExportReaderAdapter::participant),
            list(root, "interfaceRelations", SystemExportReaderAdapter::interfaceRelation),
            list(root, "contextRelations", relation -> new ContextLink(text(relation, "downstream"),
                text(relation, "upstream"), text(relation, "kind"), text(relation, "kindOrigin"))),
            list(root, "conceptualRelations", relation -> new ConceptLink(text(relation, "from"),
                text(relation, "fromPartition"), text(relation, "to"), String.join(", ", texts(relation,
                    "concepts")))));
    }

    private static Participant participant(final JsonNode node) {
        final String type = text(node, "type");
        return new Participant(text(node, "name"), type, "external".equals(type) ? text(node, "kind")
            : text(node, "status"));
    }

    private static InterfaceLink interfaceRelation(final JsonNode node) {
        final JsonNode from = node.path("from");
        final JsonNode to = node.path("to");
        return new InterfaceLink(text(from, "participant"), text(to, "participant"), text(to, "interface"),
            text(from, "client"), text(node.path("source"), "type"));
    }
}
