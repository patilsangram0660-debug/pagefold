package com.example.pagefold.service;

import com.example.pagefold.dto.BookRequest;
import com.example.pagefold.dto.CategoryCount;
import com.example.pagefold.dto.PageResponse;
import com.example.pagefold.exception.ResourceNotFoundException;
import com.example.pagefold.model.Book;
import com.example.pagefold.repository.BookRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
public class BookService {

    // Whitelist: never pass user-supplied sort names straight to the database layer
    private static final Set<String> SORTABLE = Set.of("title", "author", "price", "publishedYear", "category", "id");
    private static final int MAX_PAGE_SIZE = 50;

    private final BookRepository books;

    public BookService(BookRepository books) {
        this.books = books;
    }

    @Transactional(readOnly = true)
    public PageResponse<Book> search(String search, String category, int page, int size,
                                     String sortBy, String direction) {
        String field = SORTABLE.contains(sortBy) ? sortBy : "title";
        Sort.Direction dir = "desc".equalsIgnoreCase(direction) ? Sort.Direction.DESC : Sort.Direction.ASC;
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        return PageResponse.from(books.search(
                search == null ? "" : search.trim(),
                category == null ? "" : category.trim(),
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by(dir, field))));
    }

    @Transactional(readOnly = true)
    public Book get(Long id) {
        return books.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id " + id));
    }

    @Transactional(readOnly = true)
    public List<CategoryCount> categories() {
        return books.countByCategory();
    }

    @Transactional
    public Book create(BookRequest request) {
        return books.save(apply(new Book(), request));
    }

    @Transactional
    public Book update(Long id, BookRequest request) {
        return apply(get(id), request); // managed entity: changes are saved when the transaction commits
    }

    @Transactional
    public void delete(Long id) {
        books.delete(get(id));
    }

    private Book apply(Book book, BookRequest request) {
        book.setTitle(request.title().trim());
        book.setAuthor(request.author().trim());
        book.setCategory(request.category().trim());
        book.setDescription(request.description() == null ? null : request.description().trim());
        book.setPrice(request.price());
        book.setStock(request.stock());
        book.setPublishedYear(request.publishedYear());
        return book;
    }
}
