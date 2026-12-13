package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.process.ProcessCode.OpenPerformer;
import java.util.ArrayList;
import java.util.List;

/**
 * A proposal for {@code processes.workers} in {@code dddlens.yaml} for performers whose work type is known only at run
 * time: one pattern per registering class, the key of the work type left to fill in.
 */
public final class WorkerProposal {

    private WorkerProposal() {
    }

    /**
     * Writes the proposal.
     *
     * @param open the open performers
     * @return the lines of the proposal, starting with {@code processes:}; empty without open performers
     */
    public static List<String> lines(final List<OpenPerformer> open) {
        if (open == null || open.isEmpty()) {
            return List.of();
        }
        final List<String> lines = new ArrayList<>();
        lines.add("processes:");
        lines.add("  workers:");
        open.stream().map(performer -> performer.type().qualifiedName()).distinct().forEach(type -> {
            lines.add("    - registeredBy: " + type);
            lines.add("      workType: \"<configuration key of the work type, * for one segment>\"");
            lines.add("      kind: step");
        });
        return List.copyOf(lines);
    }
}
