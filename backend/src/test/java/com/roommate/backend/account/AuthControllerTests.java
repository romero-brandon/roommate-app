package com.roommate.backend.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.roommate.backend.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class AccountServiceTest {

    @Autowired
    private AccountService accounts;

    @Autowired
    private UserRepository users;

    private RegisterRequest request(String username, String email, String password) {
        return new RegisterRequest(username, email, password);
    }

    @Test
    void registerCreatesAccount() {
        UserView view = accounts.register(request("brandon", "brandon@example.test", "password123"));

        assertEquals("brandon", view.username());
        assertEquals("brandon@example.test", view.email());
    }

    @Test
    void registerLowercasesEmail() {
        UserView view = accounts.register(request("brandon", "Brandon@Example.TEST", "password123"));

        assertEquals("brandon@example.test", view.email());
    }

    @Test
    void registerDoesNotStorePlainPassword() {
        accounts.register(request("brandon", "brandon@example.test", "password123"));

        User saved = users.findByEmail("brandon@example.test").orElseThrow();
        assertNotEquals("password123", saved.getPasswordHash());
        assertTrue(saved.getPasswordHash().startsWith("$2"), "should be a BCrypt hash");
    }

    @Test
    void registerRejectsDuplicateEmail() {
        accounts.register(request("brandon", "brandon@example.test", "password123"));
        try {
            accounts.register(request("brandon2", "brandon@example.test", "password123"));
            fail("expected duplicate email to be rejected");
        } catch (ApiException e) {}
    }

    @Test
    void registerRejectsDuplicateEmailWithDifferentCase() {
        accounts.register(request("brandon", "brandon@example.test", "password123"));
        try {
            accounts.register(request("brandon2", "BRANDON@example.test", "password123"));
            fail("expected duplicate email to be rejected");
        } catch (ApiException e) {}
    }

    @Test
    void loginWithCorrectPasswordReturnsUser() {
        accounts.register(request("brandon", "brandon@example.test", "password123"));

        User user = accounts.authenticate("brandon@example.test", "password123");
        assertEquals("brandon", user.getUsername());
    }

    @Test
    void loginWorksWithDifferentEmailCase() {
        accounts.register(request("brandon", "brandon@example.test", "password123"));

        User user = accounts.authenticate("BRANDON@Example.test", "password123");
        assertEquals("brandon", user.getUsername());
    }

    @Test
    void loginWithWrongPasswordFails() {
        accounts.register(request("brandon", "brandon@example.test", "password123"));
        try {
            accounts.authenticate("brandon@example.test", "wrongpassword");
            fail("expected wrong password to be rejected");
        } catch (ApiException e) {
            assertEquals("Wrong email or password", e.getMessage());
        }
    }

    @Test
    void loginWithUnknownEmailGivesSameMessage() {
        try {
            accounts.authenticate("nobody@example.test", "password123");
            fail("expected unknown email to be rejected");
        } catch (ApiException e) {
            assertEquals("Wrong email or password", e.getMessage());
        }
    }

    @Test
    void getProfileReturnsRegisteredUser() {
        UserView created = accounts.register(request("brandon", "brandon@example.test", "password123"));

        UserView profile = accounts.getProfile(created.id());
        assertEquals("brandon", profile.username());
    }
}