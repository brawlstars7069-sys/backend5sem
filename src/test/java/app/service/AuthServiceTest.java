package app.service;

import app.domain.Actor;
import app.domain.ConflictException;
import app.domain.ForbiddenException;
import app.domain.NotFoundException;
import app.domain.UserAccount;
import app.domain.UserRole;
import app.domain.ValidationException;
import app.dto.UserResponse;
import app.repository.FakeUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Юнит-тесты регистрации и управления ролями (без Spring-контекста)")
class AuthServiceTest {

    private FakeUserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private AuthService authService;
    private Actor adminActor;
    private Actor userActor;

    @BeforeEach
    void setUp() {
        userRepository = new FakeUserRepository();
        passwordEncoder = new BCryptPasswordEncoder(4);
        authService = new AuthService(userRepository, passwordEncoder);

        UserAccount admin = userRepository.save(new UserAccount(null, "admin", passwordEncoder.encode("admin123"), UserRole.ADMIN));
        UserAccount user = userRepository.save(new UserAccount(null, "alice", passwordEncoder.encode("secret123"), UserRole.USER));
        adminActor = admin.toActor();
        userActor = user.toActor();
    }

    @Test
    @DisplayName("Регистрация нормализует логин, хеширует пароль и назначает роль USER")
    void register_shouldNormalizeHashAndAssignUserRole() {
        UserResponse created = authService.register("  Bob_Player  ", "password123");

        assertNotNull(created.id());
        assertEquals("bob_player", created.username());
        assertEquals(UserRole.USER, created.role());

        UserAccount stored = userRepository.findById(created.id()).orElseThrow();
        assertNotEquals("password123", stored.getPasswordHash());
        assertTrue(passwordEncoder.matches("password123", stored.getPasswordHash()));
    }

    @Test
    @DisplayName("Регистрация с уже существующим логином (без учёта регистра) отклоняется с ConflictException")
    void register_duplicateUsernameIgnoreCase_shouldThrowConflict() {
        assertThrows(ConflictException.class, () -> authService.register("ALICE", "password123"));
        assertEquals(2, userRepository.count());
    }

    @Test
    @DisplayName("Регистрация с некорректным логином или коротким паролем отклоняется с ValidationException")
    void register_invalidInputs_shouldThrowValidation() {
        assertThrows(ValidationException.class, () -> authService.register("ab", "password123"));
        assertThrows(ValidationException.class, () -> authService.register("bad:user", "password123"));
        assertThrows(ValidationException.class, () -> authService.register("bad user", "password123"));
        assertThrows(ValidationException.class, () -> authService.register("valid_user", "12345"));
        assertThrows(ValidationException.class, () -> authService.register("", "password123"));
        assertThrows(ValidationException.class, () -> authService.register("valid_user", "   "));
    }

    @Test
    @DisplayName("Просмотр всех пользователей доступен администратору и запрещён обычному пользователю")
    void getAllUsers_roleRestriction() {
        List<UserResponse> users = authService.getAllUsers(adminActor);
        assertEquals(2, users.size());

        assertThrows(ForbiddenException.class, () -> authService.getAllUsers(userActor));
    }

    @Test
    @DisplayName("Смена роли пользователя: администратор может повысить, обычный пользователь получает отказ")
    void updateUserRole_rules() {
        assertThrows(ForbiddenException.class,
                () -> authService.updateUserRole(userActor.userId(), UserRole.ADMIN, userActor));
        assertEquals(UserRole.USER, userRepository.findById(userActor.userId()).orElseThrow().getRole());

        UserResponse promoted = authService.updateUserRole(userActor.userId(), UserRole.ADMIN, adminActor);
        assertEquals(UserRole.ADMIN, promoted.role());

        assertThrows(ConflictException.class,
                () -> authService.updateUserRole(adminActor.userId(), UserRole.USER, adminActor));

        assertThrows(NotFoundException.class,
                () -> authService.updateUserRole(999L, UserRole.ADMIN, adminActor));
    }

    @Test
    @DisplayName("Защита от потери последнего администратора и повторных действий уже разжалованного админа")
    void updateUserRole_lastAdminAndDemotedActorProtection() {
        UserResponse promoted = authService.updateUserRole(userActor.userId(), UserRole.ADMIN, adminActor);
        Actor secondAdminActor = new Actor(promoted.id(), promoted.username(), UserRole.ADMIN);

        // Первый админ снимает роль со второго — остаётся 1 админ
        UserResponse demoted = authService.updateUserRole(secondAdminActor.userId(), UserRole.USER, adminActor);
        assertEquals(UserRole.USER, demoted.role());

        // Второй админ со старым Actor больше не может снять роль с первого
        assertThrows(ForbiddenException.class,
                () -> authService.updateUserRole(adminActor.userId(), UserRole.USER, secondAdminActor));
        assertEquals(UserRole.ADMIN, userRepository.findById(adminActor.userId()).orElseThrow().getRole());

        // Последнего администратора нельзя разжаловать
        assertThrows(ConflictException.class,
                () -> authService.updateUserRole(adminActor.userId(), UserRole.USER, adminActor));
    }
}
