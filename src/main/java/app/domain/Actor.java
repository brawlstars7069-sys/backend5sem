package app.domain;

import java.util.Objects;

public record Actor(Long userId, String username, UserRole role) {
    public Actor {
        Objects.requireNonNull(userId, "userId обязателен");
        Objects.requireNonNull(username, "username обязателен");
        Objects.requireNonNull(role, "role обязательна");
    }

    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }
}
