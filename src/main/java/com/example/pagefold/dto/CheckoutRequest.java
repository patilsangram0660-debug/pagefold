package com.example.pagefold.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CheckoutRequest(
        @NotEmpty(message = "Your cart is empty")
        @Size(max = 50, message = "A single order can have at most 50 different books")
        List<@Valid CartItemRequest> items,

        @NotBlank(message = "Shipping address is required")
        @Size(min = 10, max = 300, message = "Shipping address must be 10 to 300 characters")
        String shippingAddress) {
}
