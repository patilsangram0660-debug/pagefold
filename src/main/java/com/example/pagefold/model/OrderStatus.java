package com.example.pagefold.model;

public enum OrderStatus {
    PLACED,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    /**
     * Small state machine: an order can only move forward, or be cancelled before it ships.
     * PLACED -> SHIPPED -> DELIVERED, and PLACED -> CANCELLED.
     */
    public boolean canMoveTo(OrderStatus next) {
        return switch (this) {
            case PLACED -> next == SHIPPED || next == CANCELLED;
            case SHIPPED -> next == DELIVERED;
            default -> false;
        };
    }
}
