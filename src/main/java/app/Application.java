package app;

import app.domain.Computer;
import app.domain.ComputerType;
import app.domain.Player;
import app.domain.PlayerType;
import app.domain.UserAccount;
import app.domain.UserRole;
import app.repository.ComputerRepository;
import app.repository.PlayerRepository;
import app.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootApplication
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

    @Bean
    @ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
    public CommandLineRunner initData(ComputerRepository computerRepository,
                                      PlayerRepository playerRepository,
                                      UserRepository userRepository,
                                      PasswordEncoder passwordEncoder) {
        return args -> {
            UserAccount admin = userRepository.findByUsername("admin")
                    .orElseGet(() -> userRepository.save(
                            new UserAccount(null, "admin", passwordEncoder.encode("admin123"), UserRole.ADMIN)
                    ));

            // Начальное наполнение выполняется только для совершенно пустой базы,
            // чтобы не перезаписывать и не восстанавливать удалённые данные после перезапуска.
            if (computerRepository.count() == 0 && playerRepository.count() == 0) {
                computerRepository.save(new Computer(null, "PC-01", ComputerType.STANDARD, 120.0, "192.168.1.101", "RTX 4060, 144Hz, Core i5"));
                computerRepository.save(new Computer(null, "PC-02", ComputerType.STANDARD, 120.0, "192.168.1.102", "RTX 4060, 144Hz, Core i5"));
                computerRepository.save(new Computer(null, "VIP-BOOTCAMP", ComputerType.VIP, 250.0, "192.168.1.103", "RTX 4090, 240Hz, Core i9"));

                playerRepository.save(new Player(null, "NoobZombie", "+79991112233", PlayerType.REGULAR, admin));
                playerRepository.save(new Player(null, "ProGamer", "+79998887766", PlayerType.VIP, admin));
            }
        };
    }
}
