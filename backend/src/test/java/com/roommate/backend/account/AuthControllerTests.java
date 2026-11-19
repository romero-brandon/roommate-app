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
    void acc1RegisterCreatesAccount() {
        UserView view = accounts.register(request("testuser", "testuser@example.test", "password123"));

        assertEquals("testuser", view.username());
        assertEquals("testuser@example.test", view.email());
    }

    @Test
    void acc2RegisterLowercasesEmail() {
        UserView view = accounts.register(request("testuser", "TestUser@Example.TEST", "password123"));

        assertEquals("testuser@example.test", view.email());
    }

    @Test
    void acc4RegisterDoesNotStorePlainPassword() {
        accounts.register(request("testuser", "testuser@example.test", "password123"));

        User saved = users.findByEmail("testuser@example.test").orElseThrow();
        assertNotEquals("password123", saved.getPasswordHash());
        assertTrue(saved.getPasswordHash().startsWith("$2"), "should be a BCrypt hash");
    }

    @Test
    void acc5RegisterRejectsDuplicateEmail() {
        accounts.register(request("testuser", "testuser@example.test", "password123"));
        try {
            accounts.register(request("testuser2", "testuser@example.test", "password123"));
            fail("expected duplicate email to be rejected");
        } catch (ApiException e) {}
    }

    @Test
    void acc5RegisterRejectsDuplicateEmailWithDifferentCase() {
        accounts.register(request("testuser", "testuser@example.test", "password123"));
        try {
            accounts.register(request("testuser2", "TESTUSER@example.test", "password123"));
            fail("expected duplicate email to be rejected");
        } catch (ApiException e) {}
    }

    @Test
    void acc7LoginWithCorrectPasswordReturnsUser() {
        accounts.register(request("testuser", "testuser@example.test", "password123"));

        User user = accounts.authenticate("testuser@example.test", "password123");
        assertEquals("testuser", user.getUsername());
    }

    @Test
    void acc7LoginWorksWithDifferentEmailCase() {
        accounts.register(request("testuser", "testuser@example.test", "password123"));

        User user = accounts.authenticate("TESTUSER@Example.test", "password123");
        assertEquals("testuser", user.getUsername());
    }

    @Test
    void acc8LoginWithWrongPasswordFails() {
        accounts.register(request("testuser", "testuser@example.test", "password123"));
        try {
            accounts.authenticate("testuser@example.test", "wrongpassword");
            fail("expected wrong password to be rejected");
        } catch (ApiException e) {
            assertEquals("Wrong email or password", e.getMessage());
        }
    }

    @Test
    void acc8LoginWithUnknownEmailGivesSameMessage() {
        try {
            accounts.authenticate("nobody@example.test", "password123");
            fail("expected unknown email to be rejected");
        } catch (ApiException e) {
            assertEquals("Wrong email or password", e.getMessage());
        }
    }

    @Test
    void getProfileReturnsRegisteredUser() {
        UserView created = accounts.register(request("testuser", "testuser@example.test", "password123"));

        UserView profile = accounts.getProfile(created.id());
        assertEquals("testuser", profile.username());
    }
}