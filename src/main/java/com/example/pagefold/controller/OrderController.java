package com.example.pagefold.controller;

import com.example.pagefold.dto.CheckoutRequest;
import com.example.pagefold.dto.OrderResponse;
import com.example.pagefold.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders", description = "Checkout and order history for the signed-in customer")
public class OrderController {

    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Place an order from the cart")
    public OrderResponse checkout(@Valid @RequestBody CheckoutRequest request, Authentication authentication) {
        return service.checkout(authentication.getName(), request);
    }

    @GetMapping("/mine")
    @Operation(summary = "List my orders, newest first")
    public List<OrderResponse> mine(Authentication authentication) {
        return service.myOrders(authentication.getName());
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel one of my orders (only before it ships)")
    public OrderResponse cancel(@PathVariable Long id, Authentication authentication) {
        return service.cancelMine(id, authentication.getName());
    }
}
