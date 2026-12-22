package com.example.pagefold.dto;

import com.example.pagefold.model.Book;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record AdminStats(
        long totalBooks,
        long totalUsers,
        long totalOrders,
        BigDecimal revenue,
        Map<String, Long> ordersByStatus,
        List<TopBook> topBooks,
        List<Book> lowStock) {
}
