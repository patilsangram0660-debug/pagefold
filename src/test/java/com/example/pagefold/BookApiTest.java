package com.example.pagefold;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static com.example.pagefold.TestApi.bearer;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Public browsing, and role-based protection of the write endpoints. */
@SpringBootTest
@AutoConfigureMockMvc
class BookApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    private TestApi api;

    @BeforeEach
    void setUp() {
        api = new TestApi(mvc, mapper);
    }

    private Map<String, Object> bookBody(String title, String price) {
        return Map.of("title", title, "author", "Test Author", "category", "Testing",
                "description", "Created by a test", "price", new BigDecimal(price),
                "stock", 5, "publishedYear", 2020);
    }

    @Test
    void browsing_isPublic() throws Exception {
        mvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThan(0)));
    }

    @Test
    void search_findsBookByTitle_caseInsensitive() throws Exception {
        String unique = "Zebra" + UUID.randomUUID().toString().substring(0, 8);
        api.createBook(api.adminToken(), "The " + unique + " Chronicles", "300.00", 3);

        mvc.perform(get("/api/books").param("search", unique.toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("The " + unique + " Chronicles"));
    }

    @Test
    void categories_listsCountsPerCategory() throws Exception {
        mvc.perform(get("/api/books/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").isNotEmpty())
                .andExpect(jsonPath("$[0].count", greaterThan(0)));
    }

    @Test
    void unknownSortField_fallsBackInsteadOfFailing() throws Exception {
        mvc.perform(get("/api/books").param("sortBy", "passwordHash"))
                .andExpect(status().isOk());
    }

    @Test
    void createBook_withoutToken_returns401() throws Exception {
        mvc.perform(post("/api/books")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(bookBody("Anonymous Book", "100.00"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createBook_asCustomer_returns403() throws Exception {
        mvc.perform(post("/api/books")
                        .with(bearer(api.registerCustomer()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(bookBody("Customer Book", "100.00"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void createBook_withInvalidPrice_returns400() throws Exception {
        mvc.perform(post("/api/books")
                        .with(bearer(api.adminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(bookBody("Free Book", "0"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void admin_canUpdateAndDeleteABook() throws Exception {
        String admin = api.adminToken();
        long id = api.createBook(admin, "Draft Title", "200.00", 4);

        mvc.perform(put("/api/books/" + id)
                        .with(bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(bookBody("Final Title", "250.00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Final Title"))
                .andExpect(jsonPath("$.price").value(250.0));

        mvc.perform(delete("/api/books/" + id).with(bearer(admin)))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/books/" + id))
                .andExpect(status().isNotFound());
    }
}
