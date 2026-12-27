package app.controller;

import app.domain.Actor;
import app.domain.ComputerStatus;
import app.domain.ComputerType;
import app.domain.Player;
import app.domain.PlayerType;
import app.domain.UserAccount;
import app.domain.UserRole;
import app.dto.ComputerDto;
import app.dto.OccupyDto;
import app.dto.PlayerDto;
import app.dto.RegisterRequest;
import app.dto.TransferDto;
import app.dto.UpdateRoleRequest;
import app.repository.ComputerRepository;
import app.repository.PlayerRepository;
import app.repository.UserRepository;
import app.service.ClubService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@DisplayName("Сквозное тестирование HTTP API и управления доступом (Spring Security + MockMvc)")
class ClubApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ClubService clubService;

    @Autowired
    private ComputerRepository computerRepository;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Actor adminActor;

    @BeforeEach
    void setUp() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.execute(status -> {
            computerRepository.clear();
            playerRepository.clear();
            userRepository.clear();
            return null;
        });

        UserAccount admin = userRepository.save(
                new UserAccount(null, "admin", passwordEncoder.encode("admin123"), UserRole.ADMIN)
        );
        adminActor = admin.toActor();
    }

    private void registerUser(String username, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(username, password))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username.trim().toLowerCase()))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("1. Публичные эндпоинты и отказ 401 Unauthorized для неавторизованных запросов")
    void testPublicEndpointsAndUnauthorizedAccess() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.club").value("Zombie Playa Gaming Club API"));

        mockMvc.perform(get("/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("pong"));

        mockMvc.perform(post("/ping"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow"));

        // Защищённые маршруты без учётных данных -> 401 JSON (включая альтернативные пути без /api)
        mockMvc.perform(get("/api/computers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/computers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/players"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // Неверный пароль -> 401
        mockMvc.perform(get("/api/auth/me").with(httpBasic("admin", "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @DisplayName("2. Регистрация: успешная, дубликат (409), невалидные данные (400), вход по новой учётке")
    void testRegistrationAndAuthentication() throws Exception {
        registerUser("Alice", "secret123");

        // Дубликат без учёта регистра -> 409
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest("alice", "otherpass123"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Короткий пароль -> 400
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest("bob", "123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Успешный вход под новой учётной записью
        mockMvc.perform(get("/api/auth/me").with(httpBasic("alice", "secret123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    @DisplayName("3. Разделение ролей USER и ADMIN: операции управления клубом запрещены для USER (403), данные не меняются")
    void testRoleSeparation_userForbiddenOnAdminEndpoints() throws Exception {
        registerUser("alice", "alice123");
        var pc = clubService.createComputer("PC-01", ComputerType.STANDARD, 120.0, adminActor);

        ComputerDto createDto = new ComputerDto("PC-HACK", ComputerType.VIP, 999.0);
        // Попытка создания ПК через /api/computers и через /computers -> 403
        mockMvc.perform(post("/api/computers")
                        .with(httpBasic("alice", "alice123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDto)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(post("/computers")
                        .with(httpBasic("alice", "alice123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDto)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Обновление, удаление и ТО ПК запрещены обычному пользователю -> 403
        mockMvc.perform(put("/api/computers/" + pc.id())
                        .with(httpBasic("alice", "alice123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ComputerDto("HACKED", ComputerType.VIP, 1.0))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/computers/" + pc.id())
                        .with(httpBasic("alice", "alice123")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/computers/" + pc.id() + "/maintenance")
                        .with(httpBasic("alice", "alice123")))
                .andExpect(status().isForbidden());

        // Админский список пользователей и смена ролей запрещены для USER -> 403
        mockMvc.perform(get("/api/admin/users")
                        .with(httpBasic("alice", "alice123")))
                .andExpect(status().isForbidden());

        Long aliceId = userRepository.findByUsername("alice").orElseThrow().getId();
        mockMvc.perform(patch("/api/admin/users/" + aliceId + "/role")
                        .with(httpBasic("alice", "alice123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRoleRequest(UserRole.ADMIN))))
                .andExpect(status().isForbidden());

        // Проверяем, что ни одно изменение не сохранилось
        assertEquals(1, computerRepository.count());
        var pcAfter = clubService.getComputer(pc.id(), adminActor);
        assertEquals("PC-01", pcAfter.name());
        assertEquals(ComputerStatus.AVAILABLE, pcAfter.status());
        assertEquals(UserRole.USER, userRepository.findById(aliceId).orElseThrow().getRole());

        // Администратор успешно выполняет эти операции
        mockMvc.perform(get("/api/admin/users").with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(post("/api/computers/" + pc.id() + "/maintenance")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("MAINTENANCE"));

        mockMvc.perform(post("/api/computers/" + pc.id() + "/complete-maintenance")
                        .with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        mockMvc.perform(patch("/api/admin/users/" + aliceId + "/role")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRoleRequest(UserRole.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    @DisplayName("4. Принадлежность ресурсов и защита от IDOR между пользователями Alice и Bob")
    void testOwnershipAndIdorProtectionBetweenUsers() throws Exception {
        registerUser("alice", "alice123");
        registerUser("bob", "bob12345");

        var pc1 = clubService.createComputer("PC-01", ComputerType.STANDARD, 100.0, adminActor);
        var pc2 = clubService.createComputer("PC-02", ComputerType.STANDARD, 120.0, adminActor);

        // Alice пытается создать VIP-профиль -> 403 (только админ)
        mockMvc.perform(post("/api/players")
                        .with(httpBasic("alice", "alice123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlayerDto("AliceVip", "+79991110000", PlayerType.VIP))))
                .andExpect(status().isForbidden());

        // Alice и Bob создают свои REGULAR-профили
        String alicePlayerJson = mockMvc.perform(post("/api/players")
                        .with(httpBasic("alice", "alice123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlayerDto("AliceMain", "+79991112233", PlayerType.REGULAR))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerUsername").value("alice"))
                .andReturn().getResponse().getContentAsString();
        Long alicePlayerId = objectMapper.readTree(alicePlayerJson).get("id").asLong();

        String bobPlayerJson = mockMvc.perform(post("/api/players")
                        .with(httpBasic("bob", "bob12345"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlayerDto("BobMain", "+79994445566", PlayerType.REGULAR))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerUsername").value("bob"))
                .andReturn().getResponse().getContentAsString();
        Long bobPlayerId = objectMapper.readTree(bobPlayerJson).get("id").asLong();

        // GET /api/players возвращает каждому только свои профили; админ видит оба
        mockMvc.perform(get("/api/players").with(httpBasic("alice", "alice123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nickname").value("AliceMain"));

        mockMvc.perform(get("/api/players").with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Bob не может читать, редактировать или удалять профиль Alice -> 403
        mockMvc.perform(get("/api/players/" + alicePlayerId).with(httpBasic("bob", "bob12345")))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/players/" + alicePlayerId)
                        .with(httpBasic("bob", "bob12345"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlayerDto("Hacked", "+79990000000", PlayerType.REGULAR))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/players/" + alicePlayerId).with(httpBasic("bob", "bob12345")))
                .andExpect(status().isForbidden());

        // Bob не может занять компьютер, подставив чужой playerId (Alice) -> 403
        mockMvc.perform(post("/api/computers/" + pc1.id() + "/occupy")
                        .with(httpBasic("bob", "bob12345"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OccupyDto(alicePlayerId))))
                .andExpect(status().isForbidden());
        assertEquals(ComputerStatus.AVAILABLE, clubService.getComputer(pc1.id(), adminActor).status());

        // Alice занимает PC-01 своим профилем -> 200
        mockMvc.perform(post("/api/computers/" + pc1.id() + "/occupy")
                        .with(httpBasic("alice", "alice123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OccupyDto(alicePlayerId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OCCUPIED"));

        // Bob видит PC-01 занятым, но телефон Alice скрыт; сама Alice и админ видят телефон
        mockMvc.perform(get("/api/computers/" + pc1.id()).with(httpBasic("bob", "bob12345")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupiedByPlayer.nickname").value("AliceMain"))
                .andExpect(jsonPath("$.occupiedByPlayer.phone").value(nullValue()));

        mockMvc.perform(get("/api/computers/" + pc1.id()).with(httpBasic("alice", "alice123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.occupiedByPlayer.phone").value("+79991112233"));

        // Bob не может освободить или пересадить занятый Alice компьютер -> 403
        mockMvc.perform(post("/api/computers/" + pc1.id() + "/release").with(httpBasic("bob", "bob12345")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/computers/" + pc1.id() + "/transfer")
                        .with(httpBasic("bob", "bob12345"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TransferDto(pc2.id(), alicePlayerId))))
                .andExpect(status().isForbidden());

        // Состояние PC-01 не изменилось
        assertEquals(ComputerStatus.OCCUPIED, clubService.getComputer(pc1.id(), adminActor).status());
        assertEquals(alicePlayerId, clubService.getComputer(pc1.id(), adminActor).occupiedByPlayerId());

        // Alice успешно пересаживается на PC-02 и освобождает его
        mockMvc.perform(post("/api/computers/" + pc1.id() + "/transfer")
                        .with(httpBasic("alice", "alice123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TransferDto(pc2.id(), alicePlayerId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(pc2.id()))
                .andExpect(jsonPath("$.status").value("OCCUPIED"));

        mockMvc.perform(post("/api/computers/" + pc2.id() + "/release").with(httpBasic("alice", "alice123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        // Bob успешно удаляет свой свободный профиль -> 204
        mockMvc.perform(delete("/api/players/" + bobPlayerId).with(httpBasic("bob", "bob12345")))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("5. CRUD, валидация (400), 404, 409 и целостность при удалении от имени администратора")
    void testAdminCrudValidationAndIntegrity() throws Exception {
        ComputerDto createDto = new ComputerDto("PC-API-1", ComputerType.STANDARD, 150.0);
        String createdJson = mockMvc.perform(post("/api/computers")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("PC-API-1"))
                .andReturn().getResponse().getContentAsString();
        Long pcId = objectMapper.readTree(createdJson).get("id").asLong();

        // Дубликат имени ПК -> 409
        mockMvc.perform(post("/api/computers")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDto)))
                .andExpect(status().isConflict());

        // Невалидный тариф и битый JSON -> 400
        mockMvc.perform(post("/api/computers")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ComputerDto("BAD", ComputerType.STANDARD, -10.0))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/computers")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest());

        // Некорректные query-параметры и нечисловой ID -> 400
        mockMvc.perform(get("/api/players?hasActiveComputers=notabool").with(httpBasic("admin", "admin123")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/computers/xyz").with(httpBasic("admin", "admin123")))
                .andExpect(status().isBadRequest());

        // Несуществующий ресурс -> 404
        mockMvc.perform(get("/api/computers/999999").with(httpBasic("admin", "admin123")))
                .andExpect(status().isNotFound());

        // Конфликт уникальности никнейма -> 409 (а не 500)
        var p = clubService.createPlayer("UniqueNick", "+79991112200", PlayerType.REGULAR, adminActor);
        mockMvc.perform(post("/api/players")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlayerDto("UniqueNick", "+79991112299", PlayerType.VIP))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // Занимаем ПК и проверяем запрет удаления занятого ПК / игрока -> 409
        clubService.occupyComputer(pcId, p.id(), adminActor);
        mockMvc.perform(delete("/api/computers/" + pcId).with(httpBasic("admin", "admin123")))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/api/players/" + p.id()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isConflict());

        // Освобождаем и удаляем -> 204
        mockMvc.perform(post("/api/computers/" + pcId + "/release").with(httpBasic("admin", "admin123")))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/computers/" + pcId).with(httpBasic("admin", "admin123")))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/players/" + p.id()).with(httpBasic("admin", "admin123")))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("6. Защита от эскалации прав (mass-assignment, самоповышение VIP, чужой ownerId, dual-path, stateless)")
    void testSecurityHardeningEdgeCases() throws Exception {
        // Mass-assignment: попытка передать "role":"ADMIN" при регистрации игнорируется -> всегда USER
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"attacker\",\"password\":\"password123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));

        // Stateless: сервер не устанавливает JSESSIONID / Set-Cookie
        mockMvc.perform(get("/api/auth/me").with(httpBasic("attacker", "password123")))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"));

        // Dual-path защита: /players без авторизации -> 401, /admin/users и /computers/*/complete-maintenance для USER -> 403
        mockMvc.perform(get("/players"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("WWW-Authenticate"));

        mockMvc.perform(get("/admin/users").with(httpBasic("attacker", "password123")))
                .andExpect(status().isForbidden());

        var pc = clubService.createComputer("PC-SEC", ComputerType.STANDARD, 100.0, adminActor);
        mockMvc.perform(post("/computers/" + pc.id() + "/complete-maintenance")
                        .with(httpBasic("attacker", "password123")))
                .andExpect(status().isForbidden());

        // USER не может создать профиль с чужим ownerId -> 403
        mockMvc.perform(post("/api/players")
                        .with(httpBasic("attacker", "password123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlayerDto("FakeOwner", "+79990001234", PlayerType.REGULAR, adminActor.userId()))))
                .andExpect(status().isForbidden());

        // USER не может повысить свой профиль до VIP через PUT -> 403
        String ownJson = mockMvc.perform(post("/api/players")
                        .with(httpBasic("attacker", "password123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlayerDto("OwnReg", "+79990005678", PlayerType.REGULAR))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long ownId = objectMapper.readTree(ownJson).get("id").asLong();

        mockMvc.perform(put("/api/players/" + ownId)
                        .with(httpBasic("attacker", "password123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlayerDto("OwnReg", "+79990005678", PlayerType.VIP))))
                .andExpect(status().isForbidden());

        // Администратор не может снять роль ADMIN с самого себя -> 409
        mockMvc.perform(patch("/api/admin/users/" + adminActor.userId() + "/role")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateRoleRequest(UserRole.USER))))
                .andExpect(status().isConflict());

        // Слишком длинный никнейм (>100 символов) -> 400 Bad Request, а не 409/500
        String tooLongNick = "A".repeat(120);
        mockMvc.perform(post("/api/players")
                        .with(httpBasic("attacker", "password123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PlayerDto(tooLongNick, "+79990009999", PlayerType.REGULAR))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("7. Задание и редактирование IP-адреса и характеристик ПК, плюс управление старыми профилями без владельца")
    void testComputerIpSpecsAndLegacyPlayerReassignment() throws Exception {
        ComputerDto createDto = new ComputerDto(
                "PC-HW-1", ComputerType.VIP, 250.0, "192.168.10.11", "RTX 4090, 240Hz, Core i9");
        String createdJson = mockMvc.perform(post("/api/computers")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ipAddress").value("192.168.10.11"))
                .andExpect(jsonPath("$.specs").value("RTX 4090, 240Hz, Core i9"))
                .andReturn().getResponse().getContentAsString();
        Long pcId = objectMapper.readTree(createdJson).get("id").asLong();

        // Редактирование IP-адреса и характеристик
        ComputerDto updateDto = new ComputerDto(
                "PC-HW-1", ComputerType.VIP, 280.0, "192.168.10.22", "RTX 5090, 360Hz, Ryzen 9");
        mockMvc.perform(put("/api/computers/" + pcId)
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ipAddress").value("192.168.10.22"))
                .andExpect(jsonPath("$.specs").value("RTX 5090, 360Hz, Ryzen 9"));

        // Дубликат IP-адреса -> 409 Conflict
        mockMvc.perform(post("/api/computers")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ComputerDto("PC-HW-2", ComputerType.STANDARD, 120.0, "192.168.10.22", "Spec"))))
                .andExpect(status().isConflict());

        // Слишком длинный IP-адрес -> 400 Bad Request
        mockMvc.perform(post("/api/computers")
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ComputerDto("PC-HW-3", ComputerType.STANDARD, 120.0, "1".repeat(50), "Spec"))))
                .andExpect(status().isBadRequest());

        // Старый профиль без владельца (owner_id = NULL) закрыт для обычного пользователя, но доступен админу для привязки
        registerUser("alice", "alice123");
        Long aliceId = userRepository.findByUsername("alice").orElseThrow().getId();
        Player legacy = playerRepository.save(new Player(null, "OldLegend", "+79995550099", PlayerType.REGULAR, null));

        mockMvc.perform(get("/api/players/" + legacy.getId()).with(httpBasic("alice", "alice123")))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/players/" + legacy.getId())
                        .with(httpBasic("admin", "admin123"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PlayerDto("OldLegend", "+79995550099", PlayerType.REGULAR, aliceId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(aliceId))
                .andExpect(jsonPath("$.ownerUsername").value("alice"));

        mockMvc.perform(get("/api/players/" + legacy.getId()).with(httpBasic("alice", "alice123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("OldLegend"));
    }
}
