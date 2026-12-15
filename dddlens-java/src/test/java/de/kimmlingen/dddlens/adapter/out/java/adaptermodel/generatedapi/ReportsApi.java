package de.kimmlingen.dddlens.adapter.out.java.adaptermodel.generatedapi;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

/**
 * An interface generated from a specification into a package outside the own code of the fixtures.
 */
@Path("/reports")
public interface ReportsApi {

    /**
     * Reads a report.
     *
     * @param id identifier
     * @return the report
     */
    @GET
    @Path("/{id}")
    String report(@PathParam("id") String id);

    /**
     * Orders a report.
     *
     * @param request the request
     * @return the identifier
     */
    @POST
    String order(String request);

    /**
     * A method without HTTP annotation.
     */
    void plain();
}
