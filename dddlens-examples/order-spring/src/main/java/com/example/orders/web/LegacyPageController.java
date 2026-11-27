package com.example.orders.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Pages only: the start page of the web user interface.
 */
@Controller
public class LegacyPageController {

    /**
     * Start page.
     *
     * @return name of the view
     */
    @GetMapping("/")
    public String welcome() {
        return "welcome";
    }
}
