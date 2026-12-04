package com.roommate.backend.account;

import com.roommate.backend.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
    private final AccountService accounts;
    private final SecurityContextRepository contextRepository;

    public AuthController(AccountService accounts, SecurityContextRepository contextRepository) {
        this.accounts = accounts;
        this.contextRepository = contextRepository;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserView> register(@RequestBody RegisterRequest req) {
        return ApiResponse.of(accounts.register(req));
    }

    @PostMapping("/auth/login")
    public ApiResponse<UserView> login(@RequestBody LoginRequest req,
                                       HttpServletRequest request,
                                       HttpServletResponse response) {
        User user = accounts.authenticate(req.email(), req.password());

        HttpSession old = request.getSession(false);
        // Throw out any old session so it can't be reused (session fixation)
        if (old != null) old.invalidate();

        // Principal is just the user id, that's what @AuthenticationPrincipal UUID gives the other controllers
        var auth = new UsernamePasswordAuthenticationToken(user.getId(), null, List.of());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);

        return ApiResponse.of(UserView.from(user));
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        SecurityContextHolder.clearContext();
    }

    // Frontend calls this on page load to see if the session is still good
    @GetMapping("/me")
    public ApiResponse<UserView> me(@AuthenticationPrincipal UUID userId) {
        return ApiResponse.of(accounts.getProfile(userId));
    }
}