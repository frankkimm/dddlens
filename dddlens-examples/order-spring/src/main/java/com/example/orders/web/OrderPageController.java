package com.example.orders.web;

import com.example.orders.application.OrderService;
import com.example.orders.domain.Order;
import com.example.orders.domain.OrderId;
import java.util.Optional;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * Pages of the web user interface of the orders, with one method that answers with data.
 */
@Controller
@RequestMapping("/orders")
public class OrderPageController {

    private final OrderService orders;

    /**
     * Creates the controller.
     *
     * @param orders the use cases
     */
    public OrderPageController(final OrderService orders) {
        this.orders = orders;
    }

    /**
     * Page with all orders.
     *
     * @return name of the view
     */
    @GetMapping
    public String list() {
        return "orders/list";
    }

    /**
     * Page of one order.
     *
     * @param id identity
     * @return name of the view
     */
    @GetMapping("/{id}")
    public String show(@PathVariable final long id) {
        return "orders/show";
    }

    /**
     * An order as data, for the scripts of the pages.
     *
     * @param id identity
     * @return the order
     */
    @GetMapping("/{id}/data")
    @ResponseBody
    public Optional<Order> data(@PathVariable final long id) {
        return orders.find(new OrderId(id));
    }
}
