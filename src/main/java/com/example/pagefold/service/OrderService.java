package com.example.pagefold.service;

import com.example.pagefold.dto.CartItemRequest;
import com.example.pagefold.dto.CheckoutRequest;
import com.example.pagefold.dto.OrderResponse;
import com.example.pagefold.dto.PageResponse;
import com.example.pagefold.exception.ConflictException;
import com.example.pagefold.exception.ResourceNotFoundException;
import com.example.pagefold.model.Book;
import com.example.pagefold.model.CustomerOrder;
import com.example.pagefold.model.OrderItem;
import com.example.pagefold.model.OrderStatus;
import com.example.pagefold.model.User;
import com.example.pagefold.repository.BookRepository;
import com.example.pagefold.repository.CustomerOrderRepository;
import com.example.pagefold.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@Service
public class OrderService {

    private final CustomerOrderRepository orders;
    private final BookRepository books;
    private final UserRepository users;

    public OrderService(CustomerOrderRepository orders, BookRepository books, UserRepository users) {
        this.orders = orders;
        this.books = books;
        this.users = users;
    }

    /**
     * Places an order. Everything happens in ONE transaction: if any book is out of stock the
     * exception rolls back every change, so stock is never reduced for an order that failed.
     */
    @Transactional
    public OrderResponse checkout(String email, CheckoutRequest request) {
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));

        // If the same book appears twice in the cart, add the quantities together
        Map<Long, Integer> wanted = new TreeMap<>();
        for (CartItemRequest item : request.items()) {
            wanted.merge(item.bookId(), item.quantity(), Integer::sum);
        }

        // Lock these rows so a concurrent checkout cannot buy the same last copy
        List<Book> found = books.findAllForUpdate(wanted.keySet());
        if (found.size() != wanted.size()) {
            throw new ResourceNotFoundException("A book in your cart is no longer available");
        }

        CustomerOrder order = new CustomerOrder(user, request.shippingAddress().trim());
        BigDecimal total = BigDecimal.ZERO;

        for (Book book : found) {
            int quantity = wanted.get(book.getId());
            if (book.getStock() < quantity) {
                throw new ConflictException(book.getStock() == 0
                        ? "\"" + book.getTitle() + "\" is out of stock"
                        : "Only " + book.getStock() + " " + (book.getStock() == 1 ? "copy" : "copies")
                          + " of \"" + book.getTitle() + "\" left");
            }
            book.setStock(book.getStock() - quantity);
            // The price comes from the database, never from the client
            order.addItem(new OrderItem(book.getId(), book.getTitle(), book.getPrice(), quantity));
            total = total.add(book.getPrice().multiply(BigDecimal.valueOf(quantity)));
        }

        order.setTotal(total);
        return OrderResponse.from(orders.save(order));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> myOrders(String email) {
        return orders.findByUserEmailOrderByCreatedAtDesc(email.toLowerCase(Locale.ROOT)).stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional
    public OrderResponse cancelMine(Long id, String email) {
        CustomerOrder order = orders.findById(id)
                .filter(o -> o.getUser().getEmail().equalsIgnoreCase(email))
                // Same answer for "does not exist" and "belongs to someone else"
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        if (order.getStatus() != OrderStatus.PLACED) {
            throw new ConflictException("Only orders that have not shipped can be cancelled");
        }
        return changeStatus(order, OrderStatus.CANCELLED);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> allOrders(int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 50);
        return PageResponse.from(orders
                .findAll(PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "createdAt", "id")))
                .map(OrderResponse::from));
    }

    @Transactional
    public OrderResponse updateStatus(Long id, OrderStatus next) {
        CustomerOrder order = orders.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found with id " + id));
        if (!order.getStatus().canMoveTo(next)) {
            throw new ConflictException("An order that is " + order.getStatus() + " cannot become " + next);
        }
        return changeStatus(order, next);
    }

    private OrderResponse changeStatus(CustomerOrder order, OrderStatus next) {
        if (next == OrderStatus.CANCELLED) {
            // Put the copies back on the shelf (skip books that have since been deleted)
            for (OrderItem item : order.getItems()) {
                books.findById(item.getBookId())
                        .ifPresent(book -> book.setStock(book.getStock() + item.getQuantity()));
            }
        }
        order.setStatus(next);
        return OrderResponse.from(order);
    }
}
