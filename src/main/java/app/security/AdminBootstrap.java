package app.security;

import app.domain.UserAccount;
import app.domain.UserRole;
import app.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private static final Pattern VALID_USERNAME = Pattern.compile("^[a-z0-9._-]{3,50}$");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminUsername;
    private final String adminPassword;

    public AdminBootstrap(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          @Value("${app.admin.username:}") String adminUsername,
                          @Value("${app.admin.password:}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!userRepository.findAllAdminsForUpdate().isEmpty()) {
            return;
        }

        boolean hasUsername = adminUsername != null && !adminUsername.isBlank();
        boolean hasPassword = adminPassword != null && !adminPassword.isBlank();

        if (!hasUsername && !hasPassword) {
            log.info("Администратор не создан: задайте переменные окружения APP_ADMIN_USERNAME и APP_ADMIN_PASSWORD для первичной инициализации.");
            return;
        }

        if (!hasUsername || !hasPassword) {
            throw new IllegalStateException("Для инициализации администратора необходимо задать одновременно APP_ADMIN_USERNAME и APP_ADMIN_PASSWORD");
        }

        String normalized = adminUsername.trim().toLowerCase(Locale.ROOT);
        if (!VALID_USERNAME.matcher(normalized).matches()) {
            throw new IllegalStateException("Некорректный логин администратора в APP_ADMIN_USERNAME");
        }
        if (adminPassword.length() < 6 || adminPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("Пароль администратора в APP_ADMIN_PASSWORD должен содержать от 6 символов и не более 72 байт");
        }

        if (userRepository.findByUsername(normalized).isPresent()) {
            throw new IllegalStateException("Пользователь '" + normalized + "' уже существует; задайте другой APP_ADMIN_USERNAME");
        }

        userRepository.save(new UserAccount(null, normalized, passwordEncoder.encode(adminPassword), UserRole.ADMIN));
        log.info("Создана первичная учётная запись администратора '{}'", normalized);
    }
}
