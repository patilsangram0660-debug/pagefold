package com.example.pagefold.controller;

import com.example.pagefold.dto.AdminStats;
import com.example.pagefold.dto.OrderResponse;
import com.example.pagefold.dto.PageResponse;
import com.example.pagefold.dto.StatusRequest;
import com.example.pagefold.service.OrderService;
import com.example.pagefold.service.StatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Every endpoint under /api/admin requires the ADMIN role (see SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin", description = "Dashboard numbers and order management (ADMIN only)")
public class AdminController {

    private final StatsService stats;
    private final OrderService orders;

    public AdminController(StatsService stats, OrderService orders) {
        this.stats = stats;
        this.orders = orders;
    }

    @GetMapping("/stats")
    @Operation(summary = "Revenue, order counts, top sellers and low stock")
    public AdminStats stats() {
        return stats.getStats();
    }

    @GetMapping("/orders")
    @Operation(summary = "List all orders, newest first")
    public PageResponse<OrderResponse> orders(@RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        return orders.allOrders(page, size);
    }

    @PutMapping("/orders/{id}/status")
    @Operation(summary = "Move an order to its next status")
    public OrderResponse updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return orders.updateStatus(id, request.status());
    }
}
