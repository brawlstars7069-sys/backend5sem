package app.database;

import app.domain.Actor;
import app.domain.Computer;
import app.domain.ComputerStatus;
import app.domain.ComputerType;
import app.domain.ConflictException;
import app.domain.ForbiddenException;
import app.domain.NotFoundException;
import app.domain.Player;
import app.domain.PlayerType;
import app.domain.UserAccount;
import app.domain.UserRole;
import app.dto.ComputerResponse;
import app.dto.PlayerResponse;
import app.dto.UserResponse;
import app.repository.ComputerRepository;
import app.repository.JpaPlayerRepository;
import app.repository.PlayerRepository;
import app.repository.UserRepository;
import app.security.AdminBootstrap;
import app.service.AuthService;
import app.service.ClubService;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties")
@DisplayName("Интеграционные тесты БД, миграций, транзакций, N+1 и конкурентного доступа")
class ClubDatabaseTest {

    @Autowired
    private ClubService clubService;

    @Autowired
    private AuthService authService;

    @Autowired
    private ComputerRepository computerRepository;

    @Autowired
    private PlayerRepository playerRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Statistics statistics;
    private Actor adminActor;

    @TestConfiguration
    static class RollbackTestConfig {
        static volatile boolean failOnPlayerSave = false;

        @Bean
        static BeanPostProcessor playerRepoProxyPostProcessor() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof JpaPlayerRepository target) {
                        return Proxy.newProxyInstance(
                                PlayerRepository.class.getClassLoader(),
                                new Class<?>[]{PlayerRepository.class},
                                (proxy, method, args) -> {
                                    if (failOnPlayerSave && "save".equals(method.getName())) {
                                        throw new RuntimeException("Simulated DB failure mid-transaction");
                                    }
                                    try {
                                        return method.invoke(target, args);
                                    } catch (InvocationTargetException e) {
                                        throw e.getTargetException();
                                    }
                                }
                        );
                    }
                    return bean;
                }
            };
        }
    }

    @BeforeEach
    void cleanUp() {
        RollbackTestConfig.failOnPlayerSave = false;
        SessionFactory sessionFactory = entityManagerFactory.unwrap(SessionFactory.class);
        statistics = sessionFactory.getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.execute(status -> {
            computerRepository.clear();
            playerRepository.clear();
            userRepository.clear();
            return null;
        });

        UserAccount admin = userRepository.save(
                new UserAccount(null, "admin", passwordEncoder.encode("test-admin-pass"), UserRole.ADMIN)
        );
        adminActor = admin.toActor();
    }

    @Test
    @DisplayName("1. Сохранение и извлечение связанных сущностей (User -> Player <-> Computer)")
    void testSaveAndRetrieveRelatedEntities() {
        UserResponse user = authService.register("rel_user", "pass1234");
        Actor userActor = new Actor(user.id(), user.username(), user.role());

        PlayerResponse player = clubService.createPlayer("RelationalGamer", "+79991234567", PlayerType.REGULAR, userActor);
        ComputerResponse pc = clubService.createComputer("DB-PC-01", ComputerType.STANDARD, 200.0, "192.168.1.50", "RTX 4090", adminActor);

        ComputerResponse occupied = clubService.occupyComputer(pc.id(), player.id(), userActor);
        assertEquals(ComputerStatus.OCCUPIED, occupied.status());
        assertEquals(player.id(), occupied.occupiedByPlayerId());

        PlayerResponse retrievedPlayer = clubService.getPlayer(player.id(), userActor);
        assertEquals(user.id(), retrievedPlayer.ownerId());
        assertEquals("rel_user", retrievedPlayer.ownerUsername());
        assertEquals(1, retrievedPlayer.occupiedComputers().size());
        assertEquals("DB-PC-01", retrievedPlayer.occupiedComputers().get(0).name());
        assertEquals("192.168.1.50", retrievedPlayer.occupiedComputers().get(0).ipAddress());
        assertEquals("RTX 4090", retrievedPlayer.occupiedComputers().get(0).specs());

        ComputerResponse retrievedPc = clubService.getComputer(pc.id(), userActor);
        assertNotNull(retrievedPc.occupiedByPlayer());
        assertEquals("RelationalGamer", retrievedPc.occupiedByPlayer().nickname());
        assertEquals("+79991234567", retrievedPc.occupiedByPlayer().phone());
    }

    @Test
    @DisplayName("2. Проверка ссылочной целостности: запрет ссылок на несуществующие ресурсы")
    void testReferentialIntegrity_nonExistentResources() {
        ComputerResponse pc = clubService.createComputer("INTEGRITY-PC", ComputerType.STANDARD, 100.0, adminActor);
        assertThrows(NotFoundException.class, () -> clubService.occupyComputer(pc.id(), 999999L, adminActor));

        PlayerResponse player = clubService.createPlayer("Ghost", "+79990000000", PlayerType.REGULAR, adminActor);
        assertThrows(NotFoundException.class, () -> clubService.occupyComputer(999999L, player.id(), adminActor));
    }

    @Test
    @DisplayName("3. Целостность данных при удалении: запрет удаления занятого ПК и игрока с активными ПК")
    void testIntegrityOnDelete_cannotDeleteOccupiedPlayerOrComputer() {
        PlayerResponse player = clubService.createPlayer("ActivePlayer", "+79998881122", PlayerType.REGULAR, adminActor);
        ComputerResponse pc = clubService.createComputer("ACTIVE-PC", ComputerType.STANDARD, 100.0, adminActor);
        clubService.occupyComputer(pc.id(), player.id(), adminActor);

        assertThrows(ConflictException.class, () -> clubService.deleteComputer(pc.id(), adminActor));
        assertThrows(ConflictException.class, () -> clubService.deletePlayer(player.id(), adminActor));

        assertEquals(ComputerStatus.OCCUPIED, clubService.getComputer(pc.id(), adminActor).status());
        assertNotNull(clubService.getPlayer(player.id(), adminActor));
    }

    @Test
    @DisplayName("4. Атомарность и полный откат транзакции при ошибке в середине операции (All-or-Nothing)")
    void testTransactionalRollback_whenErrorOccurs_noChangesPersisted() {
        ComputerResponse fromPc = clubService.createComputer("TX-FROM", ComputerType.STANDARD, 100.0, adminActor);
        ComputerResponse toPc = clubService.createComputer("TX-TO", ComputerType.STANDARD, 120.0, adminActor);
        PlayerResponse regular = clubService.createPlayer("RegularBob", "+79993334455", PlayerType.REGULAR, adminActor);

        clubService.occupyComputer(fromPc.id(), regular.id(), adminActor);
        assertEquals(ComputerStatus.OCCUPIED, clubService.getComputer(fromPc.id(), adminActor).status());

        // Сбой происходит после изменения и сохранения обоих компьютеров (fromPc и toPc)
        RollbackTestConfig.failOnPlayerSave = true;
        try {
            assertThrows(RuntimeException.class, () ->
                    clubService.transferComputer(fromPc.id(), toPc.id(), regular.id(), adminActor)
            );
        } finally {
            RollbackTestConfig.failOnPlayerSave = false;
        }

        ComputerResponse fromAfter = clubService.getComputer(fromPc.id(), adminActor);
        ComputerResponse toAfter = clubService.getComputer(toPc.id(), adminActor);

        assertEquals(ComputerStatus.OCCUPIED, fromAfter.status());
        assertEquals(regular.id(), fromAfter.occupiedByPlayerId());
        assertEquals(ComputerStatus.AVAILABLE, toAfter.status());
        assertNull(toAfter.occupiedByPlayerId());
    }

    @Test
    @DisplayName("5. Отсутствие проблемы N+1 при выборке списка из 50 связанных объектов")
    void testNoNPlusOneQueriesOnDozensOfEntities() {
        final int count = 50;
        UserAccount adminEntity = userRepository.findByUsername("admin").orElseThrow();

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.execute(status -> {
            for (int i = 1; i <= count; i++) {
                Player p = new Player(null, "Player_" + i, "+7999000" + String.format("%04d", i), PlayerType.REGULAR, adminEntity);
                playerRepository.save(p);

                Computer c = new Computer(null, "PC_" + i, ComputerType.STANDARD, 100.0, "192.168.1." + i, "Standard Spec");
                c.setStatus(ComputerStatus.OCCUPIED);
                c.setOccupiedBy(p);
                computerRepository.save(c);
            }
            return null;
        });

        statistics.clear();
        List<PlayerResponse> players = clubService.getPlayers(null, null, null, adminActor);
        assertEquals(count, players.size());
        for (PlayerResponse p : players) {
            assertEquals(1, p.occupiedComputers().size());
            assertNotNull(p.occupiedComputers().get(0).name());
            assertEquals("admin", p.ownerUsername());
        }
        long playersSqlCount = statistics.getPrepareStatementCount();
        assertTrue(playersSqlCount <= 1, "Ожидался 1 SQL-запрос для списка игроков, выполнено: " + playersSqlCount);

        statistics.clear();
        List<ComputerResponse> computers = clubService.getComputers(null, null, null, adminActor);
        assertEquals(count, computers.size());
        for (ComputerResponse c : computers) {
            assertNotNull(c.occupiedByPlayer());
            assertNotNull(c.occupiedByPlayer().nickname());
        }
        long computersSqlCount = statistics.getPrepareStatementCount();
        assertTrue(computersSqlCount <= 1, "Ожидался 1 SQL-запрос для списка ПК, выполнено: " + computersSqlCount);
    }

    @Test
    @DisplayName("6. Обновление БД с V2 до V3 сохраняет данные без жёстко зашитого админа и нормализует ключи уникальности")
    void testFlywayUpgradeV2ToV3_preservesExistingDataWithoutHardcodedAdmin() throws Exception {
        String dbUrl = "jdbc:h2:mem:upgrade_test_" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";

        // 1. Применяем только V1 и V2 (состояние системы до Задания 4)
        Flyway flywayV2 = Flyway.configure()
                .dataSource(dbUrl, "sa", "")
                .locations("classpath:db/migration")
                .target("2")
                .load();
        flywayV2.migrate();

        // 2. Наполняем БД "старыми" данными (игроки и занятый компьютер без таблицы users и owner_id)
        try (Connection conn = DriverManager.getConnection(dbUrl, "sa", "");
             Statement st = conn.createStatement()) {
            st.executeUpdate("INSERT INTO players (nickname, phone, type, balance) VALUES ('LegacyGamer', '+79990001111', 'VIP', 500.0)");
            st.executeUpdate("INSERT INTO computers (name, type, hourly_rate, status, occupied_by_player_id, ip_address, specs) " +
                    "VALUES ('LEGACY-PC', 'VIP', 250.0, 'OCCUPIED', (SELECT id FROM players WHERE nickname = 'LegacyGamer'), '10.0.0.1', 'RTX 4090')");
        }

        // 3. Обновляем схему до последней версии (применяется V3)
        Flyway flywayLatest = Flyway.configure()
                .dataSource(dbUrl, "sa", "")
                .locations("classpath:db/migration")
                .load();
        flywayLatest.migrate();

        // 4. Проверяем, что миграция не создаёт жёстко зашитого админа, а старые данные сохранены с owner_id = NULL
        try (Connection conn = DriverManager.getConnection(dbUrl, "sa", "")) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM users");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(0, rs.getLong(1), "Миграция V3 не должна создавать учётные записи с паролями из репозитория");
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT nickname, nickname_normalized, phone, type, balance, owner_id FROM players WHERE nickname = 'LegacyGamer'");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Ранее созданный игрок должен сохраниться после миграции V3");
                assertEquals("legacygamer", rs.getString("nickname_normalized"));
                assertEquals("+79990001111", rs.getString("phone"));
                assertEquals("VIP", rs.getString("type"));
                assertEquals(500.0, rs.getDouble("balance"));
                assertNull(rs.getObject("owner_id"), "У ранее созданного профиля owner_id должен оставаться NULL до привязки админом");
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT name, name_normalized, status, occupied_by_player_id FROM computers WHERE name = 'LEGACY-PC'");
                 ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Ранее созданный компьютер должен сохраниться после миграции V3");
                assertEquals("legacy-pc", rs.getString("name_normalized"));
                assertEquals("OCCUPIED", rs.getString("status"));
                assertTrue(rs.getLong("occupied_by_player_id") > 0);
            }
        }

        // 5. Проверяем, что AdminBootstrap создаёт первичного администратора из конфигурации только при отсутствии админов
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.execute(status -> {
            userRepository.clear();
            return null;
        });

        AdminBootstrap bootstrap = new AdminBootstrap(userRepository, passwordEncoder, "init_admin", "StrongPass123!");
        tx.execute(status -> {
            bootstrap.run(new DefaultApplicationArguments());
            return null;
        });
        UserAccount createdAdmin = userRepository.findByUsername("init_admin").orElseThrow();
        assertEquals(UserRole.ADMIN, createdAdmin.getRole());
        assertTrue(passwordEncoder.matches("StrongPass123!", createdAdmin.getPasswordHash()));

        // Повторный запуск (даже с другим логином) не создаёт второго администратора, пока в системе уже есть ADMIN
        AdminBootstrap secondBootstrap = new AdminBootstrap(userRepository, passwordEncoder, "another_admin", "OtherPass123!");
        tx.execute(status -> {
            secondBootstrap.run(new DefaultApplicationArguments());
            return null;
        });
        assertEquals(1, userRepository.count());
        assertTrue(userRepository.findByUsername("another_admin").isEmpty());
    }

    @Test
    @DisplayName("7. Конкурентный доступ: при одновременном занятии одного ПК несколькими пользователями побеждает ровно один")
    void testConcurrentOccupySameComputer_onlyOneSucceeds() throws Exception {
        ComputerResponse pc = clubService.createComputer("RACE-PC", ComputerType.STANDARD, 100.0, adminActor);

        int threads = 8;
        List<Actor> actors = new ArrayList<>();
        List<Long> playerIds = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            UserResponse u = authService.register("racer_" + i, "password123");
            Actor actor = new Actor(u.id(), u.username(), u.role());
            PlayerResponse p = clubService.createPlayer("RacerNick_" + i, "+7999100000" + i, PlayerType.REGULAR, actor);
            actors.add(actor);
            playerIds.add(p.id());
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    clubService.occupyComputer(pc.id(), playerIds.get(idx), actors.get(idx));
                    successes.incrementAndGet();
                } catch (ConflictException | ConcurrencyFailureException e) {
                    conflicts.incrementAndGet();
                }
                return null;
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(1, successes.get(), "Ровно один пользователь должен занять компьютер");
        assertEquals(threads - 1, conflicts.get(), "Остальные пользователи должны получить конфликт");

        ComputerResponse finalPc = clubService.getComputer(pc.id(), adminActor);
        assertEquals(ComputerStatus.OCCUPIED, finalPc.status());
        assertNotNull(finalPc.occupiedByPlayerId());
    }

    @Test
    @DisplayName("8. Конкурентный доступ: REGULAR игрок при параллельных запросах занимает не более 1 ПК")
    void testConcurrentOccupyBySameRegularPlayer_respectsMaxLimit() throws Exception {
        UserResponse u = authService.register("fast_gamer", "password123");
        Actor actor = new Actor(u.id(), u.username(), u.role());
        PlayerResponse player = clubService.createPlayer("FastNick", "+79997776655", PlayerType.REGULAR, actor);

        int threads = 6;
        List<Long> pcIds = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            pcIds.add(clubService.createComputer("LIMIT-PC-" + i, ComputerType.STANDARD, 100.0, adminActor).id());
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final long pcId = pcIds.get(i);
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    clubService.occupyComputer(pcId, player.id(), actor);
                    successes.incrementAndGet();
                } catch (ConflictException | ConcurrencyFailureException e) {
                    conflicts.incrementAndGet();
                }
                return null;
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(1, successes.get(), "REGULAR игрок не должен занять более 1 компьютера даже при параллельных запросах");
        assertEquals(threads - 1, conflicts.get());
        assertEquals(1, clubService.getPlayer(player.id(), actor).occupiedComputerIds().size());
    }

    @Test
    @DisplayName("9. Конкурентная регистрация с одинаковым логином создаёт ровно одну учётную запись")
    void testConcurrentRegistrationSameUsername_onlyOneSucceeds() throws Exception {
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    authService.register("same_login", "password123");
                    successes.incrementAndGet();
                } catch (ConflictException | DataIntegrityViolationException e) {
                    conflicts.incrementAndGet();
                }
                return null;
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(1, successes.get());
        assertEquals(threads - 1, conflicts.get());
        assertTrue(userRepository.findByUsername("same_login").isPresent());
    }

    @Test
    @DisplayName("10. Конкурентный доступ: одновременное занятие ПК и отправка его на ТО — побеждает ровно одна операция")
    void testConcurrentOccupyVsMaintenance_mutuallyExclusive() throws Exception {
        ComputerResponse pc = clubService.createComputer("MAINT-RACE-PC", ComputerType.STANDARD, 100.0, adminActor);
        UserResponse u = authService.register("maint_racer", "password123");
        Actor userActor = new Actor(u.id(), u.username(), u.role());
        PlayerResponse player = clubService.createPlayer("MaintRacer", "+79995550011", PlayerType.REGULAR, userActor);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        Future<?> f1 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                clubService.occupyComputer(pc.id(), player.id(), userActor);
                successes.incrementAndGet();
            } catch (ConflictException | ConcurrencyFailureException e) {
                conflicts.incrementAndGet();
            }
            return null;
        });

        Future<?> f2 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                clubService.sendToMaintenance(pc.id(), adminActor);
                successes.incrementAndGet();
            } catch (ConflictException | ConcurrencyFailureException e) {
                conflicts.incrementAndGet();
            }
            return null;
        });

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        f1.get(10, TimeUnit.SECONDS);
        f2.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, successes.get(), "Должна выполниться ровно одна операция (либо occupy, либо maintenance)");
        assertEquals(1, conflicts.get(), "Вторая операция должна завершиться конфликтом");

        ComputerResponse after = clubService.getComputer(pc.id(), adminActor);
        assertTrue(after.status() == ComputerStatus.OCCUPIED || after.status() == ComputerStatus.MAINTENANCE);
        if (after.status() == ComputerStatus.MAINTENANCE) {
            assertNull(after.occupiedByPlayerId());
        } else {
            assertEquals(player.id(), after.occupiedByPlayerId());
        }
    }

    @Test
    @DisplayName("11. Конкурентный доступ: встречные пересадки (pc1->pc2 и pc2->pc1) не вызывают deadlock")
    void testConcurrentOppositeTransfers_noDeadlock() throws Exception {
        ComputerResponse pc1 = clubService.createComputer("SWAP-1", ComputerType.STANDARD, 100.0, adminActor);
        ComputerResponse pc2 = clubService.createComputer("SWAP-2", ComputerType.STANDARD, 100.0, adminActor);

        UserResponse u1 = authService.register("swap_u1", "password123");
        UserResponse u2 = authService.register("swap_u2", "password123");
        Actor a1 = new Actor(u1.id(), u1.username(), u1.role());
        Actor a2 = new Actor(u2.id(), u2.username(), u2.role());

        PlayerResponse p1 = clubService.createPlayer("SwapP1", "+79993330001", PlayerType.REGULAR, a1);
        PlayerResponse p2 = clubService.createPlayer("SwapP2", "+79993330002", PlayerType.REGULAR, a2);

        clubService.occupyComputer(pc1.id(), p1.id(), a1);
        clubService.occupyComputer(pc2.id(), p2.id(), a2);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger conflicts = new AtomicInteger();

        Future<?> f1 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                clubService.transferComputer(pc1.id(), pc2.id(), p1.id(), a1);
            } catch (ConflictException | ConcurrencyFailureException e) {
                conflicts.incrementAndGet();
            }
            return null;
        });

        Future<?> f2 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                clubService.transferComputer(pc2.id(), pc1.id(), p2.id(), a2);
            } catch (ConflictException | ConcurrencyFailureException e) {
                conflicts.incrementAndGet();
            }
            return null;
        });

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        f1.get(10, TimeUnit.SECONDS);
        f2.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(2, conflicts.get());
        assertEquals(p1.id(), clubService.getComputer(pc1.id(), adminActor).occupiedByPlayerId());
        assertEquals(p2.id(), clubService.getComputer(pc2.id(), adminActor).occupiedByPlayerId());
    }

    @Test
    @DisplayName("12. Конкурентный доступ: два администратора одновременно снимают роль друг с друга — один остаётся ADMIN")
    void testConcurrentMutualAdminDemotion_atLeastOneAdminRemains() throws Exception {
        UserResponse secondUser = authService.register("admin_two", "password123");
        authService.updateUserRole(secondUser.id(), UserRole.ADMIN, adminActor);
        Actor admin2Actor = new Actor(secondUser.id(), secondUser.username(), UserRole.ADMIN);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        Future<?> f1 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                authService.updateUserRole(admin2Actor.userId(), UserRole.USER, adminActor);
                successes.incrementAndGet();
            } catch (ConflictException | ForbiddenException | ConcurrencyFailureException e) {
                rejected.incrementAndGet();
            }
            return null;
        });

        Future<?> f2 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                authService.updateUserRole(adminActor.userId(), UserRole.USER, admin2Actor);
                successes.incrementAndGet();
            } catch (ConflictException | ForbiddenException | ConcurrencyFailureException e) {
                rejected.incrementAndGet();
            }
            return null;
        });

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        f1.get(10, TimeUnit.SECONDS);
        f2.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, successes.get(), "Должен успешно выполниться ровно один запрос на снятие роли");
        assertEquals(1, rejected.get(), "Второй запрос должен быть отклонён");

        long remainingAdmins = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.ADMIN)
                .count();
        assertEquals(1, remainingAdmins, "В системе должен остаться ровно один администратор");
    }

    @Test
    @DisplayName("13. Конкурентный доступ: одновременное создание игроков Foobar и foobar (и ПК в разном регистре) — создаётся ровно один")
    void testConcurrentCreatePlayersDifferentCase_onlyOneSucceeds() throws Exception {
        String[] variants = {"Foobar", "foobar", "FOOBAR", "FooBar"};
        int threads = variants.length;
        List<Actor> actors = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            UserResponse u = authService.register("case_user_" + i, "password123");
            actors.add(new Actor(u.id(), u.username(), u.role()));
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    clubService.createPlayer(variants[idx], "+7999666000" + idx, PlayerType.REGULAR, actors.get(idx));
                    successes.incrementAndGet();
                } catch (ConflictException | DataIntegrityViolationException e) {
                    conflicts.incrementAndGet();
                }
                return null;
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }

        assertEquals(1, successes.get(), "При одновременном создании Foobar/foobar должен создаться ровно один игрок");
        assertEquals(threads - 1, conflicts.get());
        assertEquals(1, playerRepository.count());

        // То же самое для имён компьютеров в разном регистре
        String[] pcVariants = {"Arena-PC", "arena-pc", "ARENA-PC"};
        CountDownLatch pcReady = new CountDownLatch(pcVariants.length);
        CountDownLatch pcStart = new CountDownLatch(1);
        AtomicInteger pcSuccesses = new AtomicInteger();
        AtomicInteger pcConflicts = new AtomicInteger();
        List<Future<?>> pcFutures = new ArrayList<>();

        for (int i = 0; i < pcVariants.length; i++) {
            final int idx = i;
            pcFutures.add(pool.submit(() -> {
                pcReady.countDown();
                pcStart.await(5, TimeUnit.SECONDS);
                try {
                    clubService.createComputer(pcVariants[idx], ComputerType.STANDARD, 100.0, adminActor);
                    pcSuccesses.incrementAndGet();
                } catch (ConflictException | DataIntegrityViolationException e) {
                    pcConflicts.incrementAndGet();
                }
                return null;
            }));
        }

        assertTrue(pcReady.await(5, TimeUnit.SECONDS));
        pcStart.countDown();
        for (Future<?> f : pcFutures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(1, pcSuccesses.get());
        assertEquals(pcVariants.length - 1, pcConflicts.get());
        assertEquals(1, computerRepository.count());
    }

    @Test
    @DisplayName("14. Фильтрация свободных компьютеров выполняется в БД без загрузки игроков и владельцев")
    void testFilterAvailableComputers_filtersInDatabaseWithoutLoadingPlayers() {
        UserAccount adminEntity = userRepository.findByUsername("admin").orElseThrow();

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.execute(status -> {
            for (int i = 1; i <= 10; i++) {
                Player p = new Player(null, "BusyPlayer_" + i, "+7999111" + String.format("%04d", i), PlayerType.REGULAR, adminEntity);
                playerRepository.save(p);

                Computer occupied = new Computer(null, "STD-BUSY-" + i, ComputerType.STANDARD, 100.0, "10.1.0." + i, "Spec");
                occupied.setStatus(ComputerStatus.OCCUPIED);
                occupied.setOccupiedBy(p);
                computerRepository.save(occupied);

                Computer freeStd = new Computer(null, "STD-FREE-" + i, ComputerType.STANDARD, 120.0, "10.2.0." + i, "Spec");
                computerRepository.save(freeStd);

                Computer freeVip = new Computer(null, "VIP-FREE-" + i, ComputerType.VIP, 300.0, "10.3.0." + i, "VIP Spec");
                computerRepository.save(freeVip);
            }
            return null;
        });

        statistics.clear();
        List<ComputerResponse> freeStandard = clubService.getComputers(
                ComputerType.STANDARD, ComputerStatus.AVAILABLE, 150.0, adminActor);

        assertEquals(10, freeStandard.size());
        assertTrue(freeStandard.stream().allMatch(c -> c.type() == ComputerType.STANDARD && c.status() == ComputerStatus.AVAILABLE));
        assertEquals(1, statistics.getPrepareStatementCount(), "Ожидался 1 SQL-запрос с фильтрацией в БД");
        assertEquals(10, statistics.getEntityLoadCount(),
                "При выборке свободных ПК должны загружаться только 10 сущностей Computer (без Player и UserAccount)");

        // Фильтрация игроков в БД (по типу, наличию активных ПК и поиску)
        statistics.clear();
        List<PlayerResponse> filteredPlayers = clubService.getPlayers(PlayerType.REGULAR, true, "busyplayer_1", adminActor);
        assertEquals(2, filteredPlayers.size()); // BusyPlayer_1 и BusyPlayer_10
        assertEquals(1, statistics.getPrepareStatementCount());
    }
}
