package com.example.pagefold.dto;

import com.example.pagefold.model.OrderStatus;
import jakarta.validation.constraints.NotNull;

public record StatusRequest(@NotNull(message = "Status is required") OrderStatus status) {
}
