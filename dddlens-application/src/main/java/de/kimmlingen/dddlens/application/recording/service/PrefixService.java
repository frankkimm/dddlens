package de.kimmlingen.dddlens.application.recording.service;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.recording.model.PrefixCommand;
import de.kimmlingen.dddlens.application.recording.model.PrefixResult;
import de.kimmlingen.dddlens.application.recording.port.out.WorkspaceEditPort;
import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import de.kimmlingen.dddlens.domain.workspace.Frontend;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Writes which application serves a prefix of a frontend into the workspace file of the open workspace: an existing
 * entry of the prefix is replaced, a new one appended, one without application removed.
 */
public class PrefixService {

    private final WorkspaceSnapshotService snapshots;
    private final WorkspaceEditPort edits;

    /**
     * Creates the service.
     *
     * @param snapshots the open workspace
     * @param edits     writing the workspace file
     */
    public PrefixService(final WorkspaceSnapshotService snapshots, final WorkspaceEditPort edits) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.edits = Objects.requireNonNull(edits, "edits");
    }

    /**
     * Sets or removes a prefix.
     *
     * @param command the frontend, the prefix and its application
     * @return the prefixes of the frontend now
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown frontend or application
     */
    public PrefixResult set(final PrefixCommand command) {
        final Workspace workspace = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open")).workspace();
        final Frontend frontend = workspace.frontends().stream()
            .filter(candidate -> candidate.name().equals(command.frontend())).findFirst()
            .orElseThrow(() -> new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown frontend "
                + command.frontend()));
        if (command.application() != null && workspace.applications().stream()
            .noneMatch(application -> application.name().equals(command.application()))) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown application "
                + command.application());
        }
        final PrefixMapping wanted = command.application() == null ? null
            : new PrefixMapping(command.prefix(), command.application(), command.rewrite());
        // the prefix as the workspace keeps it, normalised
        final String key = new PrefixMapping(command.prefix(), command.frontend(), null).prefix();
        final List<PrefixMapping> prefixes = new ArrayList<>();
        boolean replaced = false;
        for (final PrefixMapping prefix : frontend.prefixes()) {
            if (prefix.prefix().equals(key)) {
                replaced = true;
                if (wanted != null) {
                    prefixes.add(wanted);
                }
            } else {
                prefixes.add(prefix);
            }
        }
        if (!replaced && wanted != null) {
            prefixes.add(wanted);
        }
        final EditableText text = edits.read(workspace.file());
        edits.write(workspace.file(), text.fingerprint(), edits.withPrefixes(text, frontend.name(), prefixes));
        snapshots.open(workspace.file());
        return new PrefixResult(frontend.name(), prefixes);
    }
}
