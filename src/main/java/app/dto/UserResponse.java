package app.dto;

import app.domain.UserAccount;
import app.domain.UserRole;

public record UserResponse(
        Long id,
        String username,
        UserRole role
) {
    public static UserResponse from(UserAccount user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getRole());
    }
}
