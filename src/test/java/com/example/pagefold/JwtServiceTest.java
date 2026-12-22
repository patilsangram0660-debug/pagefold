package com.example.pagefold;

import com.example.pagefold.model.Role;
import com.example.pagefold.security.JwtService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure unit tests: no Spring, no database. */
class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-1234";

    @Test
    void generatedToken_canBeReadBack() {
        JwtService service = new JwtService(SECRET, 60);

        String token = service.generateToken("asha@test.com", Role.USER);

        assertEquals("asha@test.com", service.extractEmail(token).orElseThrow());
    }

    @Test
    void expiredToken_isRejected() {
        JwtService expiredImmediately = new JwtService(SECRET, -1);

        String token = expiredImmediately.generateToken("asha@test.com", Role.USER);

        assertTrue(expiredImmediately.extractEmail(token).isEmpty());
    }

    @Test
    void tokenSignedWithAnotherSecret_isRejected() {
        JwtService attacker = new JwtService("a-completely-different-secret-key-0000", 60);
        JwtService server = new JwtService(SECRET, 60);

        String forged = attacker.generateToken("admin@pagefold.com", Role.ADMIN);

        assertTrue(server.extractEmail(forged).isEmpty());
    }

    @Test
    void garbage_isRejected() {
        JwtService service = new JwtService(SECRET, 60);

        assertTrue(service.extractEmail("not.a.token").isEmpty());
        assertTrue(service.extractEmail("").isEmpty());
    }

    @Test
    void shortSecret_failsFast() {
        assertThrows(IllegalStateException.class, () -> new JwtService("too-short", 60));
    }
}
