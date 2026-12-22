package com.example.pagefold;

import com.example.pagefold.repository.BookRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static com.example.pagefold.TestApi.bearer;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The money path: checkout, stock handling, cancellation and the admin order workflow. */
@SpringBootTest
@AutoConfigureMockMvc
class OrderFlowTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private BookRepository books;

    private TestApi api;
    private String admin;

    @BeforeEach
    void setUp() throws Exception {
        api = new TestApi(mvc, mapper);
        admin = api.adminToken();
    }

    private int stockOf(long bookId) {
        return books.findById(bookId).orElseThrow().getStock();
    }

    private long placeOrder(String token, Object... pairs) throws Exception {
        String body = mvc.perform(post("/api/orders")
                        .with(bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(api.checkoutBody(pairs))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("id").asLong();
    }

    @Test
    void checkout_usesDatabasePrice_andReducesStock() throws Exception {
        long book = api.createBook(admin, "Checkout Book", "750.00", 10);
        String customer = api.registerCustomer();

        mvc.perform(post("/api/orders")
                        .with(bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(api.checkoutBody(book, 2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.total").value(1500.0))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].unitPrice").value(750.0));

        assertEquals(8, stockOf(book));
    }

    @Test
    void checkout_mergesDuplicateLines() throws Exception {
        long book = api.createBook(admin, "Merged Book", "100.00", 10);

        mvc.perform(post("/api/orders")
                        .with(bearer(api.registerCustomer()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(api.checkoutBody(book, 2, book, 3))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].quantity").value(5));

        assertEquals(5, stockOf(book));
    }

    @Test
    void checkout_withNotEnoughStock_returns409_andChangesNothing() throws Exception {
        long plentiful = api.createBook(admin, "Plentiful Book", "100.00", 10);
        long scarce = api.createBook(admin, "Scarce Book", "100.00", 1);

        mvc.perform(post("/api/orders")
                        .with(bearer(api.registerCustomer()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(api.checkoutBody(plentiful, 2, scarce, 3))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Scarce Book")));

        // The whole order is rolled back, including the book that WAS available
        assertEquals(10, stockOf(plentiful));
        assertEquals(1, stockOf(scarce));
    }

    @Test
    void checkout_withEmptyCart_returns400() throws Exception {
        mvc.perform(post("/api/orders")
                        .with(bearer(api.registerCustomer()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(Map.of("items", java.util.List.of(), "shippingAddress", "12 Test Street, Pune"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void checkout_withoutToken_returns401() throws Exception {
        long book = api.createBook(admin, "Locked Book", "100.00", 3);

        mvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(api.checkoutBody(book, 1))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void myOrders_onlyShowsTheCallersOrders() throws Exception {
        long book = api.createBook(admin, "Private Book", "100.00", 10);
        String alice = api.registerCustomer();
        String bob = api.registerCustomer();
        placeOrder(alice, book, 1);

        mvc.perform(get("/api/orders/mine").with(bearer(alice)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/orders/mine").with(bearer(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void cancel_restoresStock() throws Exception {
        long book = api.createBook(admin, "Cancelled Book", "100.00", 10);
        String customer = api.registerCustomer();
        long order = placeOrder(customer, book, 4);
        assertEquals(6, stockOf(book));

        mvc.perform(post("/api/orders/" + order + "/cancel").with(bearer(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(10, stockOf(book));
    }

    @Test
    void cancel_someoneElsesOrder_returns404() throws Exception {
        long book = api.createBook(admin, "Not Yours Book", "100.00", 10);
        long order = placeOrder(api.registerCustomer(), book, 1);

        mvc.perform(post("/api/orders/" + order + "/cancel").with(bearer(api.registerCustomer())))
                .andExpect(status().isNotFound());
    }

    @Test
    void admin_mustFollowTheStatusWorkflow() throws Exception {
        long book = api.createBook(admin, "Workflow Book", "100.00", 10);
        String customer = api.registerCustomer();
        long order = placeOrder(customer, book, 1);

        // PLACED cannot jump straight to DELIVERED
        mvc.perform(put("/api/admin/orders/" + order + "/status")
                        .with(bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(Map.of("status", "DELIVERED"))))
                .andExpect(status().isConflict());

        mvc.perform(put("/api/admin/orders/" + order + "/status")
                        .with(bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(Map.of("status", "SHIPPED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"));

        // Once shipped, the customer can no longer cancel
        mvc.perform(post("/api/orders/" + order + "/cancel").with(bearer(customer)))
                .andExpect(status().isConflict());
    }

    @Test
    void adminEndpoints_areForbiddenForCustomers() throws Exception {
        String customer = api.registerCustomer();

        mvc.perform(get("/api/admin/stats").with(bearer(customer)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/orders").with(bearer(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    void stats_returnsTotalsForAdmin() throws Exception {
        long book = api.createBook(admin, "Stats Book", "100.00", 10);
        placeOrder(api.registerCustomer(), book, 2);

        mvc.perform(get("/api/admin/stats").with(bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").isNumber())
                .andExpect(jsonPath("$.revenue").isNumber())
                .andExpect(jsonPath("$.ordersByStatus.PLACED").isNumber())
                .andExpect(jsonPath("$.ordersByStatus.CANCELLED").isNumber())
                .andExpect(jsonPath("$.topBooks").isArray());
    }
}
