package org.springframework.web.reactive.function.client;

/** Stand-in for the reactive HTTP client of Spring in the tests. */
public interface WebClient {

    /**
     * Creates a client with a base address.
     *
     * @param baseUrl base address
     * @return the client
     */
    static WebClient create(final String baseUrl) {
        return null;
    }

    /**
     * Starts a GET request.
     *
     * @return the request
     */
    UriSpec get();

    /**
     * Starts a POST request.
     *
     * @return the request
     */
    UriSpec post();

    /** Request that takes its address. */
    interface UriSpec {

        /**
         * Sets the address.
         *
         * @param uri       address
         * @param variables variables
         * @return the request
         */
        UriSpec uri(String uri, Object... variables);
    }
}
