package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.systemfixture;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controllers and resources the tests read endpoints from.
 */
public final class WebFixtures {

    /** Path of one order, as constant. */
    public static final String ONE = "/{id}";

    private WebFixtures() {
    }

    /** Controller for programs with paths on class and method level. */
    @RestController
    @RequestMapping({"/orders", "/v2/orders"})
    public static class OrdersController {

        /**
         * One order.
         *
         * @return order
         */
        @GetMapping(ONE)
        public String one() {
            return "";
        }

        /**
         * Places an order.
         *
         * @return order
         */
        @PostMapping
        public String place() {
            return "";
        }

        /**
         * Replaces an order.
         */
        @PutMapping(path = ONE)
        public void replace() {
            // Fixture.
        }

        /**
         * Changes an order.
         */
        @PatchMapping(ONE)
        public void change() {
            // Fixture.
        }

        /**
         * Removes an order.
         */
        @DeleteMapping(ONE)
        public void remove() {
            // Fixture.
        }

        /**
         * Answers every method.
         *
         * @return orders
         */
        @RequestMapping("/all")
        public List<String> all() {
            return List.of();
        }

        /**
         * Answers two methods.
         *
         * @return orders
         */
        @RequestMapping(path = "/search", method = {RequestMethod.GET, RequestMethod.POST})
        public List<String> search() {
            return List.of();
        }

        /**
         * Path with a placeholder of the configuration.
         *
         * @return text
         */
        @GetMapping("${export.path}/csv")
        public String export() {
            return "";
        }

        /**
         * No endpoint.
         *
         * @return text
         */
        public String helper() {
            return "";
        }
    }

    /** Controller of a web user interface with one method that answers with data. */
    @Controller
    @RequestMapping("/pages")
    public static class PagesController {

        /**
         * Page.
         *
         * @return view
         */
        @GetMapping
        public String list() {
            return "list";
        }

        /**
         * Data.
         *
         * @return data
         */
        @GetMapping("/data")
        @ResponseBody
        public String data() {
            return "";
        }

        /**
         * Data as response entity.
         *
         * @return data
         */
        @GetMapping("/entity")
        public ResponseEntity<String> entity() {
            return ResponseEntity.ok("");
        }

        /**
         * Page without result.
         */
        @PostMapping("/form")
        public void form() {
            // Fixture.
        }
    }

    /** Controller with pages only and a path from the superclass. */
    @Controller
    public static class StartController extends BaseController {

        /**
         * Start page.
         *
         * @return view
         */
        @GetMapping("/")
        public String welcome() {
            return "welcome";
        }
    }

    /** Superclass with a mapping on class level and an inherited endpoint. */
    @RequestMapping("/base")
    public abstract static class BaseController {

        /**
         * Inherited page.
         *
         * @return view
         */
        @GetMapping("/help")
        public String help() {
            return "help";
        }
    }

    /** Controller with response body on class level. */
    @Controller
    @ResponseBody
    public static class DataController {

        /**
         * Data.
         *
         * @return data
         */
        @GetMapping("/raw")
        public String raw() {
            return "";
        }
    }

    /** Resource of Jakarta REST without interface. */
    @Path("/status")
    public static class StatusResource {

        /**
         * Status.
         *
         * @return status
         */
        @GET
        public String status() {
            return "";
        }

        /**
         * Restart.
         */
        @POST
        @Path("/restart")
        public void restart() {
            // Fixture.
        }
    }

    /** Interface with Jakarta REST annotations, as generated from an API description. */
    @Path("/api")
    public interface GeneratedApi {

        /**
         * Reads.
         *
         * @return text
         */
        @GET
        @Path("/read")
        String read();
    }

    /** Resource that takes its endpoints from the interface. */
    @Path("/api")
    public static class GeneratedResource implements GeneratedApi {

        /**
         * {@inheritDoc}.
         */
        @Override
        public String read() {
            return "";
        }
    }

    /** Controller whose class and methods are not public, as Spring allows. */
    @RestController
    static class HiddenController {

        /**
         * Mapped although not public.
         *
         * @return text
         */
        @GetMapping("/hidden")
        String hidden() {
            return "";
        }

        /**
         * Private methods are not mapped.
         *
         * @return text
         */
        @GetMapping("/private")
        private String secret() {
            return "";
        }
    }

    /** No controller. */
    public static class Plain {

        /**
         * Nothing.
         *
         * @return text
         */
        @GetMapping("/plain")
        public String plain() {
            return "";
        }
    }
}
