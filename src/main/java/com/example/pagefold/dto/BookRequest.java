package com.example.pagefold.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record BookRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 200, message = "Title must be 200 characters or fewer")
        String title,

        @NotBlank(message = "Author is required")
        @Size(max = 120, message = "Author must be 120 characters or fewer")
        String author,

        @NotBlank(message = "Category is required")
        @Size(max = 60, message = "Category must be 60 characters or fewer")
        String category,

        @Size(max = 1000, message = "Description must be 1000 characters or fewer")
        String description,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.01", message = "Price must be greater than 0")
        @Digits(integer = 8, fraction = 2, message = "Price can have at most 8 digits and 2 decimals")
        BigDecimal price,

        @Min(value = 0, message = "Stock cannot be negative")
        @Max(value = 100000, message = "Stock is too large")
        int stock,

        @Min(value = 1000, message = "Published year must be 1000 or later")
        @Max(value = 2100, message = "Published year must be 2100 or earlier")
        int publishedYear) {
}
