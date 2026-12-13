package de.kimmlingen.dddlens.worker.bootstrap;

import de.kimmlingen.dddlens.worker.adapter.in.process.DocumentationWorkers;
import de.kimmlingen.dddlens.worker.adapter.out.notification.LogNotificationAdapter;
import de.kimmlingen.dddlens.worker.adapter.out.ui.DddlensUiAdapter;
import de.kimmlingen.dddlens.worker.adapter.out.ui.DddlensUiClient;
import de.kimmlingen.dddlens.worker.adapter.out.ui.RestClientProxy;
import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import de.kimmlingen.dddlens.worker.application.steps.AnalyseApplicationStep;
import de.kimmlingen.dddlens.worker.application.steps.CompareStateStep;
import de.kimmlingen.dddlens.worker.application.steps.DocumentationStep;
import de.kimmlingen.dddlens.worker.application.steps.FetchChartDependenciesStep;
import de.kimmlingen.dddlens.worker.application.steps.LoadWorkspaceStep;
import de.kimmlingen.dddlens.worker.application.steps.NotifyStep;
import de.kimmlingen.dddlens.worker.application.steps.PublishPagesStep;
import de.kimmlingen.dddlens.worker.application.steps.RenderDiagramsStep;
import io.camunda.client.CamundaClient;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

/**
 * Wires the steps with the web UI of dddlens and opens them at the engine. A host such as the web UI server opens
 * them with {@link #open(CamundaClient, URI)} in its own process and closes them again; {@link #main(String[])} runs
 * them as a process of their own, with the addresses from the environment: {@code DDDLENS_UI_URL} (default
 * {@code http://localhost:8686}), {@code ZEEBE_GRPC_ADDRESS} and {@code ZEEBE_REST_ADDRESS} (defaults of a local
 * engine without authentication).
 */
public final class WorkerMain {

    private static final Duration TIMEOUT = Duration.ofMinutes(10);

    private WorkerMain() {
    }

    /**
     * Deploys the models and opens one worker per step; closing the result closes the workers, not the client.
     *
     * @param client the client of the engine, owned by the caller
     * @param ui     address of the web UI server of dddlens the steps call
     * @return the open workers
     */
    public static DocumentationWorkers open(final CamundaClient client, final URI ui) {
        final DocumentationWorkers workers = new DocumentationWorkers(client, steps(new DddlensUiAdapter(
            RestClientProxy.create(DddlensUiClient.class, ui, TIMEOUT))));
        workers.open();
        return workers;
    }

    /**
     * Runs the workers as a process of their own until it ends.
     *
     * @param args not used
     * @throws InterruptedException if waiting is interrupted
     */
    public static void main(final String[] args) throws InterruptedException {
        final Map<String, String> environment = System.getenv();
        final CamundaClient client = CamundaClient.newClientBuilder()
            .grpcAddress(URI.create(environment.getOrDefault("ZEEBE_GRPC_ADDRESS", "http://localhost:26500")))
            .restAddress(URI.create(environment.getOrDefault("ZEEBE_REST_ADDRESS", "http://localhost:8080")))
            .preferRestOverGrpc(false).build();
        final DocumentationWorkers workers = open(client, URI.create(environment.getOrDefault("DDDLENS_UI_URL",
            "http://localhost:8686")));
        final CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            workers.close();
            client.close();
            stopped.countDown();
        }));
        stopped.await();
    }

    /**
     * The steps of the process, each with what it needs.
     *
     * @param dddlens the web UI of dddlens
     * @return the steps
     */
    static List<DocumentationStep> steps(final DddlensPort dddlens) {
        return List.of(new LoadWorkspaceStep(dddlens), new FetchChartDependenciesStep(dddlens),
            new AnalyseApplicationStep(dddlens), new CompareStateStep(dddlens), new RenderDiagramsStep(dddlens),
            new PublishPagesStep(dddlens), new NotifyStep(dddlens, new LogNotificationAdapter()));
    }
}
