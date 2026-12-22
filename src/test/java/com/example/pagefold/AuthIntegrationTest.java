package com.example.pagefold;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static com.example.pagefold.TestApi.PASSWORD;
import static com.example.pagefold.TestApi.bearer;
import static com.example.pagefold.TestApi.uniqueEmail;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Registration, login and token handling, with the real security filter chain and database. */
@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    private TestApi api;

    @BeforeEach
    void setUp() {
        api = new TestApi(mvc, mapper);
    }

    @Test
    void register_returnsTokenAndUserRole() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(Map.of("name", "Asha", "email", uniqueEmail(), "password", PASSWORD))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void register_cannotChooseTheAdminRole() throws Exception {
        // Extra "role" field is simply ignored: the DTO has no such property
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(Map.of("name", "Sneaky", "email", uniqueEmail(),
                                "password", PASSWORD, "role", "ADMIN"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void register_withDuplicateEmail_returns409() throws Exception {
        String email = uniqueEmail();
        Map<String, String> body = Map.of("name", "First", "email", email, "password", PASSWORD);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(api.json(body)))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(Map.of("name", "Second", "email", email.toUpperCase(), "password", PASSWORD))))
                .andExpect(status().isConflict());
    }

    @Test
    void register_withShortPassword_returns400() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(Map.of("name", "Asha", "email", uniqueEmail(), "password", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Password must be 8 to 72 characters")));
    }

    @Test
    void login_withWrongPassword_returns401() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(Map.of("email", "admin@pagefold.com", "password", "not-the-password"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void login_withUnknownEmail_givesTheSameMessageAsWrongPassword() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(api.json(Map.of("email", "nobody@test.com", "password", PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void me_withoutToken_returns401() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void me_withValidToken_returnsProfile() throws Exception {
        mvc.perform(get("/api/auth/me").with(bearer(api.adminToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@pagefold.com"))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void me_withTamperedToken_returns401() throws Exception {
        String token = api.registerCustomer();
        // Swap the payload for another token's payload: the signature no longer matches
        String[] mine = token.split("\\.");
        String[] other = api.adminToken().split("\\.");
        String forged = mine[0] + "." + other[1] + "." + mine[2];

        mvc.perform(get("/api/auth/me").with(bearer(forged)))
                .andExpect(status().isUnauthorized());
    }
}
