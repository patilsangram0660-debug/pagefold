package com.example.pagefold.dto;

import com.example.pagefold.model.CustomerOrder;
import com.example.pagefold.model.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(
        Long id,
        OrderStatus status,
        BigDecimal total,
        LocalDateTime createdAt,
        String shippingAddress,
        String customerName,
        String customerEmail,
        List<OrderItemResponse> items) {

    /** Call this inside a transaction: it reads lazily loaded fields (user and items). */
    public static OrderResponse from(CustomerOrder order) {
        return new OrderResponse(
                order.getId(),
                order.getStatus(),
                order.getTotal(),
                order.getCreatedAt(),
                order.getShippingAddress(),
                order.getUser().getName(),
                order.getUser().getEmail(),
                order.getItems().stream().map(OrderItemResponse::from).toList());
    }
}
