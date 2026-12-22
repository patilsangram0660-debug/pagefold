package com.example.pagefold;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Small helper so the integration tests read like a story instead of repeating request plumbing. */
final class TestApi {

    static final String PASSWORD = "Password1!";

    private final MockMvc mvc;
    private final ObjectMapper mapper;

    TestApi(MockMvc mvc, ObjectMapper mapper) {
        this.mvc = mvc;
        this.mapper = mapper;
    }

    static RequestPostProcessor bearer(String token) {
        return request -> {
            request.addHeader("Authorization", "Bearer " + token);
            return request;
        };
    }

    String json(Object value) throws Exception {
        return mapper.writeValueAsString(value);
    }

    static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@test.com";
    }

    /** Registers a brand-new customer and returns their JWT. */
    String registerCustomer() throws Exception {
        String body = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Test Customer", "email", uniqueEmail(), "password", PASSWORD))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("token").asText();
    }

    /** Signs in as the seeded demo administrator. */
    String adminToken() throws Exception {
        String body = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", "admin@pagefold.com", "password", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("token").asText();
    }

    /** Creates a book through the real API as an admin and returns its id. */
    long createBook(String adminToken, String title, String price, int stock) throws Exception {
        String body = mvc.perform(post("/api/books")
                        .with(bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", title, "author", "Test Author", "category", "Testing",
                                "description", "Created by a test", "price", new java.math.BigDecimal(price),
                                "stock", stock, "publishedYear", 2020))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = mapper.readTree(body);
        return node.get("id").asLong();
    }

    Map<String, Object> checkoutBody(Object... bookIdAndQuantityPairs) {
        java.util.List<Map<String, Object>> items = new java.util.ArrayList<>();
        for (int i = 0; i < bookIdAndQuantityPairs.length; i += 2) {
            items.add(Map.of("bookId", bookIdAndQuantityPairs[i], "quantity", bookIdAndQuantityPairs[i + 1]));
        }
        return Map.of("items", items, "shippingAddress", "12 Test Street, Pune 411001");
    }
}
