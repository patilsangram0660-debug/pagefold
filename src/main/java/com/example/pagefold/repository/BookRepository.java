package com.example.pagefold.repository;

import com.example.pagefold.dto.CategoryCount;
import com.example.pagefold.model.Book;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface BookRepository extends JpaRepository<Book, Long> {

    /** Search by title or author, optionally filtered by category. An empty string means "no filter". */
    @Query("""
            SELECT b FROM Book b
            WHERE (:search = ''
                   OR LOWER(b.title) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(b.author) LIKE LOWER(CONCAT('%', :search, '%')))
              AND (:category = '' OR b.category = :category)
            """)
    Page<Book> search(@Param("search") String search,
                      @Param("category") String category,
                      Pageable pageable);

    @Query("""
            SELECT new com.example.pagefold.dto.CategoryCount(b.category, COUNT(b))
            FROM Book b GROUP BY b.category ORDER BY b.category
            """)
    List<CategoryCount> countByCategory();

    /**
     * Locks the rows until the transaction ends (SELECT ... FOR UPDATE), so two customers
     * buying the last copy at the same moment cannot both succeed. Ordered by id so that
     * concurrent checkouts always lock in the same order, which prevents deadlocks.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Book b WHERE b.id IN :ids ORDER BY b.id")
    List<Book> findAllForUpdate(@Param("ids") Collection<Long> ids);

    List<Book> findByStockLessThanEqualOrderByStockAscTitleAsc(int stock);
}
