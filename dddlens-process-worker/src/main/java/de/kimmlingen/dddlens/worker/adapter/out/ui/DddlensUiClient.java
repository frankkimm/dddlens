package de.kimmlingen.dddlens.worker.adapter.out.ui;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import java.util.Map;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * The interface of the web UI server of dddlens, as far as the process uses it. The paths are those of
 * {@code dddlens-ui-api.yaml}; writing operations carry the key of the session.
 */
@RegisterRestClient(configKey = "dddlens-ui")
@Produces("application/json")
@Consumes("application/json")
public interface DddlensUiClient {

    /** Header that carries the key of the session. */
    String KEY = "X-Dddlens-Key";

    /**
     * The key for the writing operations of this start of the server.
     *
     * @return the session with its key
     */
    @GET
    @Path("/api/session")
    JsonNode getSession();

    /**
     * Whether a workspace is open and how its applications stand.
     *
     * @return the state
     */
    @GET
    @Path("/api/query/status")
    JsonNode getStatus();

    /**
     * The tree of resources of an application in an environment.
     *
     * @param environment the environment
     * @param app         the application
     * @return the tree
     */
    @GET
    @Path("/api/query/deployment/{environment}/{app}")
    JsonNode getDeploymentTree(@PathParam("environment") String environment, @PathParam("app") String app);

    /**
     * Analyses an application without build.
     *
     * @param app the application
     * @param key key of the session
     * @return the result
     */
    @POST
    @Path("/api/command/apps/{app}/analysis")
    JsonNode startAnalysis(@PathParam("app") String app, @HeaderParam(KEY) String key);

    /**
     * Differences between two states of the workspace.
     *
     * @param from the older state
     * @param to   the newer state
     * @return the differences
     */
    @GET
    @Path("/api/query/compare")
    JsonNode compareStates(@QueryParam("from") String from, @QueryParam("to") String to);

    /**
     * Starts a full run.
     *
     * @param key     key of the session
     * @param request what the run does
     * @return the started run
     */
    @POST
    @Path("/api/command/runs")
    JsonNode startRun(@HeaderParam(KEY) String key, Map<String, Object> request);

    /**
     * Records the outputs of the workspace as one commit.
     *
     * @param key     key of the session
     * @param request message of the commit
     * @return the commit or why there is none
     */
    @POST
    @Path("/api/command/record")
    JsonNode recordState(@HeaderParam(KEY) String key, Map<String, Object> request);

    /**
     * The end of the log of the server.
     *
     * @return the last lines
     */
    @GET
    @Path("/api/query/log")
    JsonNode getServerLog();
}
