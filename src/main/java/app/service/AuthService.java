package app.service;

import app.domain.Actor;
import app.domain.ConflictException;
import app.domain.ForbiddenException;
import app.domain.NotFoundException;
import app.domain.UserAccount;
import app.domain.UserRole;
import app.domain.ValidationException;
import app.dto.UserResponse;
import app.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private static final Pattern VALID_USERNAME = Pattern.compile("^[a-z0-9._-]{3,50}$");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(rollbackFor = Exception.class)
    public UserResponse register(String username, String password) {
        String normalized = normalizeAndValidateUsername(username);
        validatePassword(password);

        if (userRepository.findByUsername(normalized).isPresent()) {
            throw new ConflictException("Пользователь с логином '" + normalized + "' уже зарегистрирован");
        }

        String hash = passwordEncoder.encode(password);
        UserAccount saved = userRepository.save(new UserAccount(null, normalized, hash, UserRole.USER));
        return UserResponse.from(saved);
    }

    public UserResponse getCurrentUser(Actor actor) {
        if (actor == null) {
            throw new ForbiddenException("Требуется аутентификация");
        }
        UserAccount user = userRepository.findById(actor.userId())
                .orElseThrow(() -> new NotFoundException("Пользователь", actor.userId()));
        return UserResponse.from(user);
    }

    public List<UserResponse> getAllUsers(Actor actor) {
        requireAdmin(actor);
        return userRepository.findAll().stream()
                .map(UserResponse::from)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public UserResponse updateUserRole(Long userId, UserRole newRole, Actor actor) {
        requireAdmin(actor);
        if (userId == null) {
            throw new ValidationException("Идентификатор пользователя обязателен");
        }
        if (newRole == null) {
            throw new ValidationException("Роль пользователя обязательна (USER, ADMIN)");
        }

        // Блокируем всех администраторов в детерминированном порядке по ID,
        // чтобы параллельные снятия роли друг с друга не оставили систему без администратора.
        List<UserAccount> admins = userRepository.findAllAdminsForUpdate().stream()
                .filter(u -> u.getRole() == UserRole.ADMIN)
                .toList();

        boolean actorStillAdmin = admins.stream()
                .anyMatch(a -> Objects.equals(a.getId(), actor.userId()));
        if (!actorStillAdmin) {
            throw new ForbiddenException("Учётная запись больше не обладает правами администратора");
        }

        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь", userId));

        if (user.getRole() == UserRole.ADMIN && newRole != UserRole.ADMIN) {
            if (Objects.equals(user.getId(), actor.userId())) {
                throw new ConflictException("Нельзя снять роль ADMIN с собственной учётной записи");
            }
            if (admins.size() <= 1) {
                throw new ConflictException("Нельзя снять роль ADMIN с последнего администратора в системе");
            }
        }

        user.setRole(newRole);
        return UserResponse.from(userRepository.save(user));
    }

    private void requireAdmin(Actor actor) {
        if (actor == null || !actor.isAdmin()) {
            throw new ForbiddenException("Операция доступна только администратору");
        }
    }

    private String normalizeAndValidateUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new ValidationException("Логин обязателен");
        }
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        if (!VALID_USERNAME.matcher(normalized).matches()) {
            throw new ValidationException("Логин должен содержать 3–50 символов (латинские буквы, цифры, '.', '_', '-')");
        }
        return normalized;
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank()) {
            throw new ValidationException("Пароль обязателен");
        }
        if (password.length() < 6 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ValidationException("Пароль должен содержать от 6 символов и не более 72 байт");
        }
    }
}
