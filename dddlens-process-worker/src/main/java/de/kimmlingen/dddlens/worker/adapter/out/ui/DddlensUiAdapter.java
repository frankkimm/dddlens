package de.kimmlingen.dddlens.worker.adapter.out.ui;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.worker.adapter.out.ui.RestClientProxy.WebUiException;
import de.kimmlingen.dddlens.worker.application.model.AnalysisOutcome;
import de.kimmlingen.dddlens.worker.application.model.RecordedState;
import de.kimmlingen.dddlens.worker.application.model.WorkspaceState;
import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import de.kimmlingen.dddlens.worker.domain.StateComparison;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Calls the use cases of dddlens through the interface of its web UI server.
 */
public class DddlensUiAdapter implements DddlensPort {

    /** State the comparison compares with: what the project directories have now. */
    static final String WORKING = "WORKING";

    private static final int FORBIDDEN = 403;

    private final DddlensUiClient client;

    private String key;

    /**
     * Creates the adapter.
     *
     * @param client the client of the web UI server
     */
    public DddlensUiAdapter(final DddlensUiClient client) {
        this.client = Objects.requireNonNull(client, "client");
    }

    @Override
    public WorkspaceState workspace() {
        final JsonNode status = client.getStatus();
        final List<String> applications = new ArrayList<>();
        status.path("applications").forEach(card -> applications.add(card.path("ref").path("id").asText()));
        return new WorkspaceState(status.path("open").asBoolean(), text(status.path("name")), applications);
    }

    @Override
    public int deploymentResources(final String environment, final String application) {
        int cards = 0;
        for (final JsonNode frame : client.getDeploymentTree(environment, application).path("frames")) {
            for (final JsonNode row : frame.path("rows")) {
                cards += row.path("cards").size();
            }
        }
        return cards;
    }

    @Override
    public AnalysisOutcome analyse(final String application) {
        final JsonNode analysis = withKey(session -> client.startAnalysis(application, session));
        return new AnalysisOutcome(application, analysis.path("run").asBoolean()
            && !analysis.path("finished").isNull(), text(analysis.path("status")));
    }

    @Override
    public StateComparison compareWithWorking(final String from) {
        final JsonNode comparison = client.compareStates(from, WORKING);
        return new StateComparison(comparison.path("from").asText(from), comparison.path("to").asText(WORKING),
            comparison.path("differences").size());
    }

    @Override
    public String render() {
        final Map<String, Object> request = new LinkedHashMap<>();
        request.put("record", false);
        request.put("build", false);
        return withKey(session -> client.startRun(session, request)).path("id").asText();
    }

    @Override
    public RecordedState record(final String message) {
        final JsonNode result = withKey(session -> client.recordState(session, Map.of("message", message)));
        return new RecordedState(result.path("committed").asBoolean(), text(result.path("commit")),
            text(result.path("reason")));
    }

    @Override
    public String serverLog() {
        final List<String> lines = new ArrayList<>();
        client.getServerLog().path("lines").forEach(line -> lines.add(line.asText()));
        return String.join("\n", lines);
    }

    /**
     * Calls a writing operation with the key of the session. The key is asked for once; the server makes a new one
     * whenever it starts, so a refused call asks again and repeats once.
     */
    private JsonNode withKey(final Function<String, JsonNode> call) {
        try {
            return call.apply(key(false));
        } catch (final WebUiException e) {
            if (e.status() != FORBIDDEN) {
                throw e;
            }
            return call.apply(key(true));
        }
    }

    private synchronized String key(final boolean renew) {
        if (key == null || renew) {
            key = client.getSession().path("key").asText();
        }
        return key;
    }

    private static String text(final JsonNode node) {
        return node.isMissingNode() || node.isNull() ? null : node.asText();
    }
}
