package com.roommate.backend.account;

import java.util.UUID;

public record UserView(UUID id, String username, String email, boolean verified) {
    public static UserView from(User user) {
        return new UserView(user.getId(), user.getUsername(), user.getEmail(), user.getVerifiedAt() != null);
    }
}