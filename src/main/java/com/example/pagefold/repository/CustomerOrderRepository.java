package com.example.pagefold.repository;

import com.example.pagefold.dto.TopBook;
import com.example.pagefold.model.CustomerOrder;
import com.example.pagefold.model.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, Long> {

    // Fetch the customer together with each page of orders (one query instead of one per row)
    @Override
    @EntityGraph(attributePaths = {"user"})
    Page<CustomerOrder> findAll(Pageable pageable);

    List<CustomerOrder> findByUserEmailOrderByCreatedAtDesc(String email);

    // Returns null when there are no matching orders
    @Query("SELECT SUM(o.total) FROM CustomerOrder o WHERE o.status <> :excluded")
    BigDecimal sumRevenue(@Param("excluded") OrderStatus excluded);

    @Query("SELECT o.status, COUNT(o) FROM CustomerOrder o GROUP BY o.status")
    List<Object[]> countByStatus();

    @Query("""
            SELECT new com.example.pagefold.dto.TopBook(i.bookTitle, SUM(i.quantity))
            FROM OrderItem i
            WHERE i.customerOrder.status <> :excluded
            GROUP BY i.bookTitle
            ORDER BY SUM(i.quantity) DESC
            """)
    List<TopBook> findTopBooks(@Param("excluded") OrderStatus excluded, Pageable pageable);
}
