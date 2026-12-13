package de.kimmlingen.dddlens.worker.bootstrap;

import de.kimmlingen.dddlens.worker.adapter.out.ui.DddlensUiAdapter;
import de.kimmlingen.dddlens.worker.adapter.out.ui.DddlensUiClient;
import de.kimmlingen.dddlens.worker.adapter.out.ui.RestClientProxy;
import de.kimmlingen.dddlens.worker.application.steps.DocumentationStep;
import java.net.URI;
import java.time.Duration;
import java.util.List;

/**
 * Gives the tests of other packages the steps as the worker wires them; nothing is called.
 */
public final class WorkerMainAccess {

    private WorkerMainAccess() {
    }

    /**
     * The steps of the worker.
     *
     * @return the steps
     */
    public static List<DocumentationStep> steps() {
        return WorkerMain.steps(new DddlensUiAdapter(RestClientProxy.create(DddlensUiClient.class, URI.create(
            "http://localhost:1"), Duration.ofSeconds(1))));
    }
}
