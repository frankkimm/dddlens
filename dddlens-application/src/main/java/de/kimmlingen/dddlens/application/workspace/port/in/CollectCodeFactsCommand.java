package de.kimmlingen.dddlens.application.workspace.port.in;

import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import java.util.List;

/**
 * The modules whose code is counted.
 *
 * @param analysed the analysed modules
 */
public record CollectCodeFactsCommand(List<ProjectModule> analysed) {

    /**
     * Copies the list.
     *
     * @param analysed modules; {@code null} becomes empty
     */
    public CollectCodeFactsCommand {
        analysed = analysed == null ? List.of() : List.copyOf(analysed);
    }
}
