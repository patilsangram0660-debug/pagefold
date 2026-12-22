package com.example.pagefold.config;

import com.example.pagefold.dto.CartItemRequest;
import com.example.pagefold.dto.CheckoutRequest;
import com.example.pagefold.model.Book;
import com.example.pagefold.model.OrderStatus;
import com.example.pagefold.model.Role;
import com.example.pagefold.model.User;
import com.example.pagefold.repository.BookRepository;
import com.example.pagefold.repository.CustomerOrderRepository;
import com.example.pagefold.repository.UserRepository;
import com.example.pagefold.service.OrderService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.util.List;

/**
 * Creates demo accounts, books and a few orders on first start, so the app is not empty.
 * Each part only runs if its table is empty, so restarting against a real database is safe.
 */
@Configuration
public class DataLoader {

    @Bean
    CommandLineRunner seedData(UserRepository users, BookRepository books, CustomerOrderRepository orders,
                               OrderService orderService, PasswordEncoder encoder,
                               @Value("${app.seed.admin-email}") String adminEmail,
                               @Value("${app.seed.admin-password}") String adminPassword,
                               @Value("${app.seed.reader-email}") String readerEmail,
                               @Value("${app.seed.reader-password}") String readerPassword) {
        return args -> {
            if (users.count() == 0) {
                users.save(new User("Pagefold Admin", adminEmail, encoder.encode(adminPassword), Role.ADMIN));
                users.save(new User("Demo Reader", readerEmail, encoder.encode(readerPassword), Role.USER));
            }

            List<Book> catalogue = books.count() == 0 ? books.saveAll(sampleBooks()) : List.of();

            if (orders.count() == 0 && catalogue.size() >= 12) {
                seedOrders(orderService, catalogue, readerEmail);
            }
        };
    }

    private void seedOrders(OrderService orderService, List<Book> catalogue, String readerEmail) {
        String address = "12 MG Road, Indiranagar, Bengaluru 560038";

        var delivered = orderService.checkout(readerEmail, new CheckoutRequest(List.of(
                new CartItemRequest(catalogue.get(0).getId(), 1),
                new CartItemRequest(catalogue.get(2).getId(), 1)), address));
        orderService.updateStatus(delivered.id(), OrderStatus.SHIPPED);
        orderService.updateStatus(delivered.id(), OrderStatus.DELIVERED);

        var shipped = orderService.checkout(readerEmail, new CheckoutRequest(List.of(
                new CartItemRequest(catalogue.get(5).getId(), 2)), address));
        orderService.updateStatus(shipped.id(), OrderStatus.SHIPPED);

        orderService.checkout(readerEmail, new CheckoutRequest(List.of(
                new CartItemRequest(catalogue.get(10).getId(), 1),
                new CartItemRequest(catalogue.get(2).getId(), 1)), address));
    }

    private List<Book> sampleBooks() {
        return List.of(
                book("Clean Code", "Robert C. Martin", "Technology",
                        "Practical habits for writing code that other people can read, change and trust.", 899, 14, 2008),
                book("Effective Java", "Joshua Bloch", "Technology",
                        "Item-by-item advice on using the Java language and its libraries well.", 949, 9, 2018),
                book("Designing Data-Intensive Applications", "Martin Kleppmann", "Technology",
                        "How databases, queues and distributed systems really work, and the trade-offs behind them.", 1199, 4, 2017),
                book("The Pragmatic Programmer", "Andrew Hunt and David Thomas", "Technology",
                        "Timeless advice on craft, tooling and thinking like a working software developer.", 849, 11, 2019),
                book("Head First Java", "Kathy Sierra and Bert Bates", "Technology",
                        "A visual, puzzle-filled introduction to Java for beginners.", 799, 18, 2005),

                book("The Alchemist", "Paulo Coelho", "Fiction",
                        "A shepherd's journey across the desert in search of his personal legend.", 349, 40, 1988),
                book("The Guide", "R. K. Narayan", "Fiction",
                        "A railway guide in a small Indian town is mistaken for a holy man.", 299, 22, 1958),
                book("The God of Small Things", "Arundhati Roy", "Fiction",
                        "A family, a river and a secret in Kerala, told across two timelines.", 399, 16, 1997),
                book("Nineteen Eighty-Four", "George Orwell", "Fiction",
                        "A chilling story of surveillance, propaganda and the fight to think freely.", 299, 30, 1949),
                book("To Kill a Mockingbird", "Harper Lee", "Fiction",
                        "A young girl watches her father defend a man in a prejudiced Southern town.", 349, 0, 1960),

                book("A Brief History of Time", "Stephen Hawking", "Science",
                        "From the Big Bang to black holes, explained for curious non-physicists.", 449, 20, 1988),
                book("Cosmos", "Carl Sagan", "Science",
                        "A tour of the universe and humanity's place in it.", 499, 12, 1980),
                book("The Selfish Gene", "Richard Dawkins", "Science",
                        "A gene's-eye view of evolution that changed how we talk about biology.", 429, 3, 1976),

                book("Sapiens", "Yuval Noah Harari", "History",
                        "A short history of how humans came to dominate the planet.", 549, 25, 2011),
                book("The Discovery of India", "Jawaharlal Nehru", "History",
                        "Nehru's reflections on India's past, written during imprisonment.", 499, 10, 1946),
                book("Guns, Germs, and Steel", "Jared Diamond", "History",
                        "Why some societies grew powerful while others did not.", 529, 7, 1997),

                book("The Lean Startup", "Eric Ries", "Business",
                        "Build, measure, learn: a method for testing ideas before betting on them.", 599, 15, 2011),
                book("Zero to One", "Peter Thiel", "Business",
                        "Notes on building companies that create something genuinely new.", 449, 2, 2014),
                book("The Psychology of Money", "Morgan Housel", "Business",
                        "Short stories about how people think about money and risk.", 399, 28, 2020),

                book("Atomic Habits", "James Clear", "Self-help",
                        "Small daily changes that compound into big results.", 499, 35, 2018),
                book("Deep Work", "Cal Newport", "Self-help",
                        "Rules for focused success in a distracted world.", 449, 13, 2016),

                book("Wings of Fire", "A. P. J. Abdul Kalam", "Biography",
                        "The life of India's missile man and president, told in his own words.", 299, 19, 1999));
    }

    private Book book(String title, String author, String category, String description,
                      int price, int stock, int year) {
        return new Book(title, author, category, description, BigDecimal.valueOf(price), stock, year);
    }
}
