package com.example.pagefold.dto;

import com.example.pagefold.model.OrderItem;

import java.math.BigDecimal;

public record OrderItemResponse(Long bookId, String title, BigDecimal unitPrice, int quantity, BigDecimal subtotal) {

    public static OrderItemResponse from(OrderItem item) {
        return new OrderItemResponse(
                item.getBookId(),
                item.getBookTitle(),
                item.getUnitPrice(),
                item.getQuantity(),
                item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
    }
}
