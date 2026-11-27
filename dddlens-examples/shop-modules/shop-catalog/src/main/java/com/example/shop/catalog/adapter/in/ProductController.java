package com.example.shop.catalog.adapter.in;

import com.example.shop.catalog.application.FindProduct;
import com.example.shop.catalog.domain.ProductId;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Interface of the catalog for the browser.
 */
@RestController
@RequestMapping("/products")
public class ProductController {

    private final FindProduct findProduct;

    /**
     * Creates the controller.
     *
     * @param findProduct the use case
     */
    public ProductController(final FindProduct findProduct) {
        this.findProduct = findProduct;
    }

    /**
     * Returns the price of a product.
     *
     * @param id the number of the product
     * @return the price in cent
     */
    @GetMapping
    public long price(final long id) {
        return findProduct.find(new ProductId(id)).price().cents();
    }
}
