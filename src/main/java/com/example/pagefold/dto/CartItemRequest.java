package com.example.pagefold.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Only the book id and quantity come from the client. The price is always read from the database. */
public record CartItemRequest(
        @NotNull(message = "Book id is required") Long bookId,

        @Min(value = 1, message = "Quantity must be at least 1")
        @Max(value = 20, message = "You can order at most 20 copies of one book")
        int quantity) {
}
