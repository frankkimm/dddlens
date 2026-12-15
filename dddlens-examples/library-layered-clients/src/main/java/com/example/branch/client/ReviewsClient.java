package com.example.branch.client;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * REST client of a review service that is not part of the workspace.
 */
@RegisterRestClient(configKey = "reviews")
@Path("/reviews")
public interface ReviewsClient {

    /**
     * Reviews of a book.
     *
     * @param isbn number of the book
     * @return the reviews
     */
    @GET
    @Path("/{isbn}")
    String reviews(@PathParam("isbn") String isbn);
}
