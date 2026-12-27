package app.dto;

import app.domain.UserRole;
import jakarta.validation.constraints.NotNull;

public record UpdateRoleRequest(
        @NotNull(message = "Роль обязательна (USER, ADMIN)")
        UserRole role
) {}
