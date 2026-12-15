package de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture;

import jakarta.ws.rs.client.Client;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Clients of partner systems the tests read.
 */
public final class ClientFixtures {

    /** Address as {@code static final} field. */
    public static final String SHIPPING = "https://shipping.example.com/api/shipments?express=true";

    private ClientFixtures() {
    }

    /** Declared client with name and address. */
    @FeignClient(name = "stock", url = "http://stock:8080", path = "/stock")
    public interface StockClient {

        /**
         * Reads the stock.
         *
         * @param item item
         * @return stock
         */
        @GetMapping("/{item}")
        int stock(@PathVariable("item") String item);

        /**
         * Reserves.
         *
         * @return reservation
         */
        @PostMapping("/reservations")
        String reserve();
    }

    /** Declared client with only a value. */
    @FeignClient("billing")
    public interface BillingClient {

        /**
         * Pays.
         *
         * @return payment
         */
        @PostMapping("/payments")
        String pay();
    }

    /** Calls with {@code RestTemplate}: constant in the method and in a field, and an exchange. */
    public static class TemplateCaller {

        private final RestTemplate rest = new RestTemplate();

        /**
         * Reads a route.
         *
         * @return route
         */
        public String route() {
            return rest.getForObject("http://routing.example.com/routes/{id}", String.class, 1);
        }

        /**
         * Creates a shipment.
         *
         * @return shipment
         */
        public String ship() {
            return rest.postForObject(SHIPPING, "", String.class);
        }

        /**
         * Deletes with exchange.
         */
        public void cancel() {
            rest.exchange("http://routing.example.com/routes/1", HttpMethod.DELETE, null, String.class);
        }
    }

    /** Calls with the fluent clients: base address of the builder and paths of the calls. */
    public static class FluentCaller {

        private final WebClient web = WebClient.create("http://catalogue:9000");

        private final RestClient rest = RestClient.create();

        /**
         * Reads the catalogue.
         *
         * @return nothing
         */
        public Object items() {
            return web.get().uri("/items/{id}", 1);
        }

        /**
         * Reads a price.
         *
         * @return nothing
         */
        public Object price() {
            return rest.get().uri("/prices");
        }
    }

    /** Calls with the client of Jakarta REST. */
    public static class JakartaCaller {

        private final Client client;

        /**
         * Creates the caller.
         *
         * @param client the client
         */
        public JakartaCaller(final Client client) {
            this.client = client;
        }

        /**
         * Reads the weather.
         *
         * @return weather
         */
        public String weather() {
            return client.target("http://weather.example.com").path("forecast").request().get(String.class);
        }
    }

    /** Calls an address from the configuration, given to the constructor with a default. */
    public static class ConstructorConfiguredCaller {

        private final String address;

        private final RestTemplate rest = new RestTemplate();

        /**
         * Creates the caller.
         *
         * @param address the address
         */
        public ConstructorConfiguredCaller(
                @org.eclipse.microprofile.config.inject.ConfigProperty(name = "partner.url",
                    defaultValue = "http://localhost:8081") final String address) {
            this.address = address;
        }

        /**
         * Records.
         *
         * @param entry entry
         */
        public void record(final String entry) {
            rest.postForObject(address, entry, Void.class);
        }
    }

    /** Calls an address from the configuration. */
    public static class ConfiguredCaller {

        @Value("${audit.url}")
        private String address;

        @Value("${audit.timeout}")
        private String timeout;

        private final RestTemplate rest = new RestTemplate();

        /**
         * Records.
         *
         * @param entry entry
         */
        public void record(final String entry) {
            rest.postForObject(address, entry, Void.class);
        }
    }

    /** Calls an address only known at run time. */
    public static class UnknownCaller {

        private final RestTemplate rest = new RestTemplate();

        /**
         * Calls.
         *
         * @param address address
         * @return text
         */
        public String call(final String address) {
            return rest.getForObject(address, String.class);
        }
    }

    /** Client described with the annotations of resources that names its partner in the configuration. */
    @org.eclipse.microprofile.rest.client.inject.RegisterRestClient(configKey = "ledger")
    @jakarta.ws.rs.Path("/entries")
    public interface KeyedRestClient {

        /**
         * Books an entry.
         *
         * @param entry entry
         */
        @jakarta.ws.rs.POST
        void book(String entry);
    }

    /** Client described with the annotations of resources without configuration key. */
    @org.eclipse.microprofile.rest.client.inject.RegisterRestClient
    @jakarta.ws.rs.Path("/entries")
    public interface PlainRestClient {

        /**
         * Books an entry.
         *
         * @param entry entry
         */
        @jakarta.ws.rs.POST
        void book(String entry);
    }

    /** Client extending an interface generated outside the own code. */
    @org.eclipse.microprofile.rest.client.inject.RegisterRestClient(configKey = "reporting")
    public interface GeneratedRestClient extends
            de.kimmlingen.dddlens.adapter.out.java.adaptermodel.generatedapi.ReportsApi, AutoCloseable {
    }

    /** Makes no HTTP call. */
    public static class Quiet {

        /**
         * Nothing.
         *
         * @return text
         */
        public String nothing() {
            return "http://not.called";
        }
    }
}
