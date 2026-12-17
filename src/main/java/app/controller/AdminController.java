package app.controller;

import app.dto.UpdateRoleRequest;
import app.dto.UserResponse;
import app.security.ClubUserDetails;
import app.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/admin", "/admin"})
public class AdminController {

    private final AuthService authService;

    public AdminController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/users")
    public List<UserResponse> getUsers(@AuthenticationPrincipal ClubUserDetails principal) {
        return authService.getAllUsers(principal.toActor());
    }

    @PatchMapping("/users/{id}/role")
    public UserResponse updateUserRole(@PathVariable Long id,
                                       @Valid @RequestBody UpdateRoleRequest request,
                                       @AuthenticationPrincipal ClubUserDetails principal) {
        return authService.updateUserRole(id, request.role(), principal.toActor());
    }
}
