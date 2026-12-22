package com.example.pagefold;

import com.example.pagefold.model.OrderStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderStatusTest {

    @Test
    void placed_canShipOrBeCancelled() {
        assertTrue(OrderStatus.PLACED.canMoveTo(OrderStatus.SHIPPED));
        assertTrue(OrderStatus.PLACED.canMoveTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.PLACED.canMoveTo(OrderStatus.DELIVERED));
    }

    @Test
    void shipped_canOnlyBeDelivered() {
        assertTrue(OrderStatus.SHIPPED.canMoveTo(OrderStatus.DELIVERED));
        assertFalse(OrderStatus.SHIPPED.canMoveTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.SHIPPED.canMoveTo(OrderStatus.PLACED));
    }

    @Test
    void finishedOrders_cannotChange() {
        for (OrderStatus next : OrderStatus.values()) {
            assertFalse(OrderStatus.DELIVERED.canMoveTo(next));
            assertFalse(OrderStatus.CANCELLED.canMoveTo(next));
        }
    }
}
