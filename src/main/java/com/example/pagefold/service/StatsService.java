package com.example.pagefold.service;

import com.example.pagefold.dto.AdminStats;
import com.example.pagefold.dto.TopBook;
import com.example.pagefold.model.Book;
import com.example.pagefold.model.OrderStatus;
import com.example.pagefold.repository.BookRepository;
import com.example.pagefold.repository.CustomerOrderRepository;
import com.example.pagefold.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class StatsService {

    private static final int LOW_STOCK_LIMIT = 5;

    private final BookRepository books;
    private final UserRepository users;
    private final CustomerOrderRepository orders;

    public StatsService(BookRepository books, UserRepository users, CustomerOrderRepository orders) {
        this.books = books;
        this.users = users;
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public AdminStats getStats() {
        // Revenue ignores cancelled orders. SUM returns null when there are no rows.
        BigDecimal revenue = orders.sumRevenue(OrderStatus.CANCELLED);

        // Every status is present (even with zero orders) so the dashboard always has the same shape
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (OrderStatus status : OrderStatus.values()) {
            byStatus.put(status.name(), 0L);
        }
        for (Object[] row : orders.countByStatus()) {
            byStatus.put(((OrderStatus) row[0]).name(), (Long) row[1]);
        }

        List<TopBook> topBooks = orders.findTopBooks(OrderStatus.CANCELLED, PageRequest.of(0, 5));
        List<Book> lowStock = books.findByStockLessThanEqualOrderByStockAscTitleAsc(LOW_STOCK_LIMIT);

        return new AdminStats(books.count(), users.count(), orders.count(),
                revenue == null ? BigDecimal.ZERO : revenue, byStatus, topBooks, lowStock);
    }
}
