package com.roommate.backend.account;

import com.roommate.backend.common.ApiException;
import java.util.UUID;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {
    private final UserRepository users;
    private final PasswordEncoder encoder;

    public AccountService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    // Creates a new account, 422 if bad input and 409 if email/username is taken
    @Transactional 
    public UserView register(RegisterRequest req) {
        String username = "";
        String email = "";
        String password = "";

        if (req.username() != null) { 
            username = req.username().trim();
        }

        if (req.email() != null) { 
            // Store emails lowercase so casing doesn't create duplicate accounts
            email = req.email().trim().toLowerCase();
        }
        
        if (req.password() != null) { 
            password = req.password();
        }

        if (username.length() < 2 || username.length() > 50)
            throw invalid("Username must be 2 to 50 characters");
        if (!email.contains("@"))
            throw invalid("Enter a valid email");
        if (password.length() < 8)
            throw invalid("Password must be at least 8 characters");
        if (users.existsByEmail(email))
            throw new ApiException(HttpStatus.CONFLICT, "Conflict", "That email is already registered");
        if (users.existsByUsername(username))
            throw new ApiException(HttpStatus.CONFLICT, "Conflict", "That username is taken");

        // Hash the password, never store the plain one
        User user = users.save(new User(username, email, encoder.encode(password)));
        return UserView.from(user);
    }

    // Checks email + password, every failure gives the same error so emails can't be guessed
    @Transactional(readOnly = true)
    public User authenticate(String email, String password) {
        if (email == null || password == null) {
            throw wrongCredentials();
        }

        Optional<User> found = users.findByEmail(email.trim().toLowerCase());
        if (found.isEmpty()) {
            throw wrongCredentials();
        }

        User user = found.get();
        if (!encoder.matches(password, user.getPasswordHash())) {
            throw wrongCredentials();
        }
        return user;
    }

    @Transactional(readOnly = true)
    public UserView getProfile(UUID userId) {
        Optional<User> found = users.findById(userId);
        if (found.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Unauthenticated", "Not logged in");
        }
        return UserView.from(found.get());
    }

    private ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ValidationError", message);
    }

    private ApiException wrongCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Unauthenticated", "Wrong email or password");
    }
}
