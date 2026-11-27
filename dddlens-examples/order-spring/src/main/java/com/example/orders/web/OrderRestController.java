package com.example.orders.web;

import com.example.orders.application.OrderService;
import com.example.orders.domain.Order;
import com.example.orders.domain.OrderId;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Orders for programs: paths on class and method level, two paths for one method, a path from a constant and one
 * with a placeholder of the configuration.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderRestController {

    /** Path of a single order. */
    static final String ORDER = "/{id}";

    private final OrderService orders;

    /**
     * Creates the controller.
     *
     * @param orders the use cases
     */
    public OrderRestController(final OrderService orders) {
        this.orders = orders;
    }

    /**
     * Returns an order.
     *
     * @param id identity
     * @return the order
     */
    @GetMapping(ORDER)
    public ResponseEntity<Order> get(@PathVariable final long id) {
        return ResponseEntity.of(orders.find(new OrderId(id)));
    }

    /**
     * Places an order.
     *
     * @param amount amount in cent
     * @return the order
     */
    @PostMapping
    public Order place(final long amount) {
        return orders.place(amount);
    }

    /**
     * Cancels an order.
     *
     * @param id identity
     */
    @DeleteMapping(ORDER)
    public void cancel(@PathVariable final long id) {
        // Nothing runs.
    }

    /**
     * Searches the orders; answers every HTTP method on two paths.
     *
     * @return the orders
     */
    @RequestMapping(path = {"/search", "/find"})
    public List<Order> search() {
        return orders.all();
    }

    /**
     * Exports the orders below a path of the configuration.
     *
     * @return the orders
     */
    @GetMapping("${orders.export-path}/csv")
    public String export() {
        return "";
    }
}
