package app.service;

import app.domain.Actor;
import app.domain.ComputerStatus;
import app.domain.ComputerType;
import app.domain.ConflictException;
import app.domain.ForbiddenException;
import app.domain.NotFoundException;
import app.domain.Player;
import app.domain.PlayerType;
import app.domain.UserAccount;
import app.domain.UserRole;
import app.domain.ValidationException;
import app.dto.ComputerResponse;
import app.dto.PlayerResponse;
import app.repository.FakeComputerRepository;
import app.repository.FakePlayerRepository;
import app.repository.FakeUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Юнит-тесты доменной логики и прав доступа Zombie Playa (без Spring-контекста)")
class ClubServiceTest {

    private FakeComputerRepository computerRepository;
    private FakePlayerRepository playerRepository;
    private FakeUserRepository userRepository;
    private ClubService service;

    private Actor admin;
    private Actor alice;
    private Actor bob;

    @BeforeEach
    void setUp() {
        computerRepository = new FakeComputerRepository();
        playerRepository = new FakePlayerRepository();
        userRepository = new FakeUserRepository();
        service = new ClubService(computerRepository, playerRepository, userRepository);

        UserAccount adminUser = userRepository.save(new UserAccount(null, "admin", "hash", UserRole.ADMIN));
        UserAccount aliceUser = userRepository.save(new UserAccount(null, "alice", "hash", UserRole.USER));
        UserAccount bobUser = userRepository.save(new UserAccount(null, "bob", "hash", UserRole.USER));

        admin = adminUser.toActor();
        alice = aliceUser.toActor();
        bob = bobUser.toActor();
    }

    @Nested
    @DisplayName("1. Успешные сценарии (Happy Path)")
    class SuccessfulScenarios {

        @Test
        @DisplayName("Создание и получение компьютера")
        void createAndGetComputer_shouldSucceed() {
            ComputerResponse created = service.createComputer("PC-01", ComputerType.STANDARD, 120.0, admin);
            assertNotNull(created.id());
            assertEquals("PC-01", created.name());
            assertEquals(ComputerType.STANDARD, created.type());
            assertEquals(120.0, created.hourlyRate());
            assertEquals(ComputerStatus.AVAILABLE, created.status());
            assertNull(created.occupiedByPlayerId());

            ComputerResponse fetched = service.getComputer(created.id(), alice);
            assertEquals(created.id(), fetched.id());
            assertEquals("PC-01", fetched.name());
        }

        @Test
        @DisplayName("Создание VIP компьютера")
        void createVipComputer_shouldSucceed() {
            ComputerResponse vip = service.createComputer("VIP-01", ComputerType.VIP, 300.0, admin);
            assertEquals(ComputerType.VIP, vip.type());
            assertEquals(300.0, vip.hourlyRate());
        }

        @Test
        @DisplayName("Фильтрация компьютеров по типу, статусу и тарифу")
        void getComputers_withFilters_shouldReturnMatching() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 150.0, admin);
            ComputerResponse vip = service.createComputer("VIP-01", ComputerType.VIP, 300.0, admin);
            service.sendToMaintenance(pc2.id(), admin);

            assertEquals(3, service.getComputers(null, null, null, admin).size());
            assertEquals(1, service.getComputers(ComputerType.VIP, null, null, admin).size());
            assertEquals(2, service.getComputers(ComputerType.STANDARD, null, null, admin).size());
            assertEquals(1, service.getComputers(null, ComputerStatus.MAINTENANCE, null, admin).size());
            assertEquals(2, service.getComputers(null, null, 150.0, admin).size());
            assertEquals(1, service.getComputers(ComputerType.STANDARD, ComputerStatus.AVAILABLE, 120.0, admin).size());
            assertEquals(pc1.id(), service.getComputers(ComputerType.STANDARD, ComputerStatus.AVAILABLE, 120.0, admin).get(0).id());
            assertEquals(vip.id(), service.getComputers(ComputerType.VIP, ComputerStatus.AVAILABLE, null, admin).get(0).id());
        }

        @Test
        @DisplayName("Обновление параметров компьютера, включая IP-адрес и характеристики")
        void updateComputer_shouldUpdateFields() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0,
                    "192.168.1.10", "RTX 4060, 144Hz", admin);
            assertEquals("192.168.1.10", pc.ipAddress());
            assertEquals("RTX 4060, 144Hz", pc.specs());

            ComputerResponse updated = service.updateComputer(pc.id(), "PC-01-PRO", ComputerType.VIP, 250.0,
                    "192.168.1.20", "RTX 4090, 240Hz", admin);

            assertEquals("PC-01-PRO", updated.name());
            assertEquals(ComputerType.VIP, updated.type());
            assertEquals(250.0, updated.hourlyRate());
            assertEquals("192.168.1.20", updated.ipAddress());
            assertEquals("RTX 4090, 240Hz", updated.specs());
        }

        @Test
        @DisplayName("Удаление свободного компьютера")
        void deleteComputer_whenAvailable_shouldRemove() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            service.deleteComputer(pc.id(), admin);

            assertThrows(NotFoundException.class, () -> service.getComputer(pc.id(), admin));
            assertTrue(service.getComputers(null, null, null, admin).isEmpty());
        }

        @Test
        @DisplayName("Создание, получение и фильтрация игроков")
        void createAndFilterPlayers_shouldSucceed() {
            PlayerResponse regular = service.createPlayer("NoobZombie", "+79991112233", PlayerType.REGULAR, alice);
            PlayerResponse vip = service.createPlayer("ProGamer", "+79998887766", PlayerType.VIP, admin);
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            service.occupyComputer(pc.id(), regular.id(), alice);

            assertEquals(2, service.getPlayers(null, null, null, admin).size());
            assertEquals(1, service.getPlayers(PlayerType.VIP, null, null, admin).size());
            assertEquals(1, service.getPlayers(null, true, null, admin).size());
            assertEquals(1, service.getPlayers(null, false, null, admin).size());
            assertEquals(1, service.getPlayers(null, null, "zombie", admin).size());
            assertEquals(1, service.getPlayers(null, null, "8887766", admin).size());

            PlayerResponse fetched = service.getPlayer(vip.id(), admin);
            assertEquals("ProGamer", fetched.nickname());
            assertEquals(admin.userId(), fetched.ownerId());
        }

        @Test
        @DisplayName("Обновление данных игрока")
        void updatePlayer_shouldUpdateFields() {
            PlayerResponse player = service.createPlayer("Noob", "+79991112233", PlayerType.REGULAR, alice);
            PlayerResponse updated = service.updatePlayer(player.id(), "Pro", "+79994445566", PlayerType.VIP, admin);

            assertEquals("Pro", updated.nickname());
            assertEquals("+79994445566", updated.phone());
            assertEquals(PlayerType.VIP, updated.type());
        }

        @Test
        @DisplayName("Удаление игрока без активных компьютеров")
        void deletePlayer_withoutActiveComputers_shouldRemove() {
            PlayerResponse player = service.createPlayer("Ghost", "+79990001122", PlayerType.REGULAR, alice);
            service.deletePlayer(player.id(), alice);

            assertThrows(NotFoundException.class, () -> service.getPlayer(player.id(), admin));
        }

        @Test
        @DisplayName("REGULAR игрок успешно занимает STANDARD компьютер")
        void occupyComputer_regularOnStandard_shouldSucceed() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 120.0, admin);
            PlayerResponse player = service.createPlayer("Noob", "+79991112233", PlayerType.REGULAR, alice);

            ComputerResponse occupied = service.occupyComputer(pc.id(), player.id(), alice);
            assertEquals(ComputerStatus.OCCUPIED, occupied.status());
            assertEquals(player.id(), occupied.occupiedByPlayerId());

            PlayerResponse updatedPlayer = service.getPlayer(player.id(), alice);
            assertTrue(updatedPlayer.occupiedComputerIds().contains(pc.id()));
            assertEquals(1, updatedPlayer.occupiedComputerIds().size());
        }

        @Test
        @DisplayName("Освобождение компьютера успешно снимает занятость")
        void releaseComputer_whenOccupied_shouldBecomeAvailable() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 120.0, admin);
            PlayerResponse player = service.createPlayer("Noob", "+79991112233", PlayerType.REGULAR, alice);
            service.occupyComputer(pc.id(), player.id(), alice);

            ComputerResponse released = service.releaseComputer(pc.id(), alice);
            assertEquals(ComputerStatus.AVAILABLE, released.status());
            assertNull(released.occupiedByPlayerId());

            PlayerResponse updatedPlayer = service.getPlayer(player.id(), alice);
            assertTrue(updatedPlayer.occupiedComputerIds().isEmpty());
        }

        @Test
        @DisplayName("Жизненный цикл техобслуживания: отправка и завершение")
        void maintenanceLifecycle_shouldTransitionCorrectly() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 120.0, admin);

            ComputerResponse inMaintenance = service.sendToMaintenance(pc.id(), admin);
            assertEquals(ComputerStatus.MAINTENANCE, inMaintenance.status());

            ComputerResponse available = service.completeMaintenance(pc.id(), admin);
            assertEquals(ComputerStatus.AVAILABLE, available.status());
        }

        @Test
        @DisplayName("VIP игрок может занять до 2-х компьютеров, включая VIP зону")
        void vipPlayer_canOccupyTwoComputersIncludingVip() {
            ComputerResponse std = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse vipPc = service.createComputer("VIP-01", ComputerType.VIP, 300.0, admin);
            PlayerResponse vipPlayer = service.createPlayer("ProGamer", "+79998887766", PlayerType.VIP, alice.userId(), admin);

            service.occupyComputer(std.id(), vipPlayer.id(), alice);
            service.occupyComputer(vipPc.id(), vipPlayer.id(), alice);

            PlayerResponse updatedVip = service.getPlayer(vipPlayer.id(), alice);
            assertEquals(2, updatedVip.occupiedComputerIds().size());
            assertTrue(updatedVip.occupiedComputerIds().contains(std.id()));
            assertTrue(updatedVip.occupiedComputerIds().contains(vipPc.id()));
        }

        @Test
        @DisplayName("Проверка доменных свойств и скидок типов игроков")
        void playerTypes_shouldExposeExpectedLimitsAndDiscounts() {
            PlayerResponse regular = service.createPlayer("Reg", "+7111", PlayerType.REGULAR, alice);
            PlayerResponse vip = service.createPlayer("Vip", "+7222", PlayerType.VIP, admin);

            assertEquals(1, regular.maxComputers());
            assertEquals(0.0, regular.discountPercent());

            assertEquals(2, vip.maxComputers());
            assertEquals(20.0, vip.discountPercent());
        }

        @Test
        @DisplayName("Возвращаемые снимки состояния (DTO) неизменяемы и изолированы от последующих операций")
        void returnedSnapshots_shouldBeImmutableAndIsolated() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse vip = service.createPlayer("ProGamer", "+79998887766", PlayerType.VIP, admin);

            service.occupyComputer(pc1.id(), vip.id(), admin);
            PlayerResponse snapshotBeforeSecondOccupy = service.getPlayer(vip.id(), admin);

            assertThrows(UnsupportedOperationException.class,
                    () -> snapshotBeforeSecondOccupy.occupiedComputerIds().add(999L));

            service.occupyComputer(pc2.id(), vip.id(), admin);

            assertEquals(1, snapshotBeforeSecondOccupy.occupiedComputerIds().size());
            assertTrue(snapshotBeforeSecondOccupy.occupiedComputerIds().contains(pc1.id()));

            PlayerResponse snapshotAfterSecondOccupy = service.getPlayer(vip.id(), admin);
            assertEquals(2, snapshotAfterSecondOccupy.occupiedComputerIds().size());
        }

        @Test
        @DisplayName("Атомарная пересадка игрока на другой компьютер (transferComputer)")
        void transferComputer_shouldAtomicallyReleaseFromAndOccupyTo() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 120.0, admin);
            PlayerResponse player = service.createPlayer("Mover", "+79995556677", PlayerType.REGULAR, alice);

            service.occupyComputer(pc1.id(), player.id(), alice);

            ComputerResponse transferred = service.transferComputer(pc1.id(), pc2.id(), player.id(), alice);
            assertEquals(pc2.id(), transferred.id());
            assertEquals(ComputerStatus.OCCUPIED, transferred.status());
            assertEquals(player.id(), transferred.occupiedByPlayerId());

            ComputerResponse pc1After = service.getComputer(pc1.id(), alice);
            assertEquals(ComputerStatus.AVAILABLE, pc1After.status());
            assertNull(pc1After.occupiedByPlayerId());

            PlayerResponse playerAfter = service.getPlayer(player.id(), alice);
            assertEquals(1, playerAfter.occupiedComputerIds().size());
            assertTrue(playerAfter.occupiedComputerIds().contains(pc2.id()));
        }
    }

    @Nested
    @DisplayName("2. Ошибки и конфликты (Error Scenarios)")
    class ErrorScenarios {

        @Test
        @DisplayName("Получение несуществующего компьютера выбрасывает NotFoundException")
        void getComputer_notFound_shouldThrowNotFoundException() {
            NotFoundException ex = assertThrows(NotFoundException.class, () -> service.getComputer(999L, alice));
            assertTrue(ex.getMessage().contains("999"));
        }

        @Test
        @DisplayName("Получение несуществующего игрока выбрасывает NotFoundException")
        void getPlayer_notFound_shouldThrowNotFoundException() {
            NotFoundException ex = assertThrows(NotFoundException.class, () -> service.getPlayer(999L, alice));
            assertTrue(ex.getMessage().contains("999"));
        }

        @Test
        @DisplayName("Создание компьютера с дублирующимся именем выбрасывает ConflictException")
        void createComputer_duplicateName_shouldThrowConflictException() {
            service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.createComputer("pc-01", ComputerType.VIP, 200.0, admin));
            assertTrue(ex.getMessage().contains("уже существует"));
        }

        @Test
        @DisplayName("Дубликат IP-адреса при создании или обновлении компьютера выбрасывает ConflictException")
        void computer_duplicateIpAddress_shouldThrowConflictException() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, "10.0.0.1", "Spec 1", admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 100.0, "10.0.0.2", "Spec 2", admin);

            assertThrows(ConflictException.class,
                    () -> service.createComputer("PC-03", ComputerType.STANDARD, 100.0, "10.0.0.1", "Spec 3", admin));
            assertThrows(ConflictException.class,
                    () -> service.updateComputer(pc2.id(), "PC-02", ComputerType.STANDARD, 100.0, "10.0.0.1", "Spec 2", admin));

            // Сохранение того же IP-адреса для того же компьютера разрешено
            assertDoesNotThrow(() ->
                    service.updateComputer(pc1.id(), "PC-01", ComputerType.STANDARD, 120.0, "10.0.0.1", "Upgraded", admin));
        }

        @Test
        @DisplayName("Слишком длинный IP-адрес или характеристики выбрасывают ValidationException")
        void computer_invalidIpOrSpecsLength_shouldThrowValidationException() {
            String tooLongIp = "1".repeat(46);
            String tooLongSpecs = "S".repeat(256);
            assertThrows(ValidationException.class,
                    () -> service.createComputer("PC-LONG-IP", ComputerType.STANDARD, 100.0, tooLongIp, "ok", admin));
            assertThrows(ValidationException.class,
                    () -> service.createComputer("PC-LONG-SPEC", ComputerType.STANDARD, 100.0, "10.0.0.9", tooLongSpecs, admin));
        }

        @Test
        @DisplayName("Создание игрока с дублирующимся телефоном выбрасывает ConflictException")
        void createPlayer_duplicatePhone_shouldThrowConflictException() {
            service.createPlayer("Gamer1", "+79991112233", PlayerType.REGULAR, alice);
            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.createPlayer("Gamer2", "+79991112233", PlayerType.REGULAR, bob));
            assertTrue(ex.getMessage().contains("уже зарегистрирован"));
        }

        @Test
        @DisplayName("Создание игрока с дублирующимся никнеймом выбрасывает ConflictException")
        void createPlayer_duplicateNickname_shouldThrowConflictException() {
            service.createPlayer("Gamer1", "+79991112233", PlayerType.REGULAR, alice);
            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.createPlayer("Gamer1", "+79994445566", PlayerType.REGULAR, bob));
            assertTrue(ex.getMessage().contains("уже зарегистрирован"));
        }

        @Test
        @DisplayName("Обновление игрока с дублирующимся никнеймом выбрасывает ConflictException")
        void updatePlayer_duplicateNickname_shouldThrowConflictException() {
            service.createPlayer("Gamer1", "+79991112233", PlayerType.REGULAR, alice);
            PlayerResponse p2 = service.createPlayer("Gamer2", "+79994445566", PlayerType.REGULAR, bob);
            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.updatePlayer(p2.id(), "Gamer1", "+79994445566", PlayerType.REGULAR, bob));
            assertTrue(ex.getMessage().contains("уже зарегистрирован"));
        }

        @Test
        @DisplayName("Попытка занять уже занятый компьютер выбрасывает ConflictException")
        void occupyComputer_alreadyOccupied_shouldThrowConflictException() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse p1 = service.createPlayer("Gamer1", "+79991112233", PlayerType.REGULAR, alice);
            PlayerResponse p2 = service.createPlayer("Gamer2", "+79992223344", PlayerType.REGULAR, bob);

            service.occupyComputer(pc.id(), p1.id(), alice);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.occupyComputer(pc.id(), p2.id(), bob));
            assertTrue(ex.getMessage().contains("уже занят"));
        }

        @Test
        @DisplayName("Попытка занять компьютер на ТО выбрасывает ConflictException")
        void occupyComputer_underMaintenance_shouldThrowConflictException() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse p = service.createPlayer("Gamer1", "+79991112233", PlayerType.REGULAR, alice);
            service.sendToMaintenance(pc.id(), admin);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.occupyComputer(pc.id(), p.id(), alice));
            assertTrue(ex.getMessage().contains("техобслуживании"));
        }

        @Test
        @DisplayName("REGULAR игрок пытается занять VIP компьютер выбрасывает ConflictException")
        void occupyComputer_regularAccessingVip_shouldThrowConflictException() {
            ComputerResponse vipPc = service.createComputer("VIP-01", ComputerType.VIP, 300.0, admin);
            PlayerResponse regular = service.createPlayer("Noob", "+79991112233", PlayerType.REGULAR, alice);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.occupyComputer(vipPc.id(), regular.id(), alice));
            assertTrue(ex.getMessage().contains("не имеет доступа"));
        }

        @Test
        @DisplayName("REGULAR игрок превышает лимит (максимум 1) выбрасывает ConflictException")
        void occupyComputer_regularExceedingLimit_shouldThrowConflictException() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse regular = service.createPlayer("Noob", "+79991112233", PlayerType.REGULAR, alice);

            service.occupyComputer(pc1.id(), regular.id(), alice);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.occupyComputer(pc2.id(), regular.id(), alice));
            assertTrue(ex.getMessage().contains("исчерпал лимит"));
        }

        @Test
        @DisplayName("VIP игрок превышает лимит (максимум 2) выбрасывает ConflictException")
        void occupyComputer_vipExceedingLimit_shouldThrowConflictException() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc3 = service.createComputer("VIP-01", ComputerType.VIP, 300.0, admin);
            PlayerResponse vip = service.createPlayer("Pro", "+79998887766", PlayerType.VIP, admin);

            service.occupyComputer(pc1.id(), vip.id(), admin);
            service.occupyComputer(pc2.id(), vip.id(), admin);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.occupyComputer(pc3.id(), vip.id(), admin));
            assertTrue(ex.getMessage().contains("исчерпал лимит"));
        }

        @Test
        @DisplayName("Освобождение незанятого компьютера выбрасывает ConflictException")
        void releaseComputer_notOccupied_shouldThrowConflictException() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ConflictException ex = assertThrows(ConflictException.class, () -> service.releaseComputer(pc.id(), admin));
            assertTrue(ex.getMessage().contains("не занят"));
        }

        @Test
        @DisplayName("Удаление занятого компьютера выбрасывает ConflictException")
        void deleteComputer_occupied_shouldThrowConflictException() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse p = service.createPlayer("Gamer", "+79991112233", PlayerType.REGULAR, alice);
            service.occupyComputer(pc.id(), p.id(), alice);

            ConflictException ex = assertThrows(ConflictException.class, () -> service.deleteComputer(pc.id(), admin));
            assertTrue(ex.getMessage().contains("Невозможно удалить"));
        }

        @Test
        @DisplayName("Удаление игрока с активными компьютерами выбрасывает ConflictException")
        void deletePlayer_withActiveComputers_shouldThrowConflictException() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse p = service.createPlayer("Gamer", "+79991112233", PlayerType.REGULAR, alice);
            service.occupyComputer(pc.id(), p.id(), alice);

            ConflictException ex = assertThrows(ConflictException.class, () -> service.deletePlayer(p.id(), alice));
            assertTrue(ex.getMessage().contains("Нельзя удалить"));
        }

        @Test
        @DisplayName("Отправка занятого компьютера на ТО выбрасывает ConflictException")
        void sendToMaintenance_whenOccupied_shouldThrowConflictException() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse p = service.createPlayer("Gamer", "+79991112233", PlayerType.REGULAR, alice);
            service.occupyComputer(pc.id(), p.id(), alice);

            ConflictException ex = assertThrows(ConflictException.class, () -> service.sendToMaintenance(pc.id(), admin));
            assertTrue(ex.getMessage().contains("Нельзя отправить"));
        }

        @Test
        @DisplayName("Повторная отправка на ТО выбрасывает ConflictException")
        void sendToMaintenance_alreadyUnderMaintenance_shouldThrowConflictException() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            service.sendToMaintenance(pc.id(), admin);

            ConflictException ex = assertThrows(ConflictException.class, () -> service.sendToMaintenance(pc.id(), admin));
            assertTrue(ex.getMessage().contains("уже находится на обслуживании"));
        }

        @Test
        @DisplayName("Завершение обслуживания компьютера, который не на ТО, выбрасывает ConflictException")
        void completeMaintenance_notUnderMaintenance_shouldThrowConflictException() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ConflictException ex = assertThrows(ConflictException.class, () -> service.completeMaintenance(pc.id(), admin));
            assertTrue(ex.getMessage().contains("не находится на обслуживании"));
        }

        @Test
        @DisplayName("Изменение типа компьютера пока он занят выбрасывает ConflictException")
        void updateComputer_changeTypeWhileOccupied_shouldThrowConflictException() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse p = service.createPlayer("Gamer", "+79991112233", PlayerType.REGULAR, alice);
            service.occupyComputer(pc.id(), p.id(), alice);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.updateComputer(pc.id(), "PC-01", ComputerType.VIP, 250.0, admin));
            assertTrue(ex.getMessage().contains("Нельзя изменить категорию"));
        }

        @Test
        @DisplayName("Понижение VIP до REGULAR при наличии 2-х компьютеров выбрасывает ConflictException")
        void downgradeVipToRegular_withMultipleComputers_shouldThrowConflictException() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse vip = service.createPlayer("Pro", "+79998887766", PlayerType.VIP, admin);

            service.occupyComputer(pc1.id(), vip.id(), admin);
            service.occupyComputer(pc2.id(), vip.id(), admin);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.updatePlayer(vip.id(), "Pro", "+79998887766", PlayerType.REGULAR, admin));
            assertTrue(ex.getMessage().contains("Нельзя перевести"));
        }

        @Test
        @DisplayName("Понижение VIP до REGULAR при занятом VIP месте выбрасывает ConflictException")
        void downgradeVipToRegular_withVipComputer_shouldThrowConflictException() {
            ComputerResponse vipPc = service.createComputer("VIP-01", ComputerType.VIP, 300.0, admin);
            PlayerResponse vip = service.createPlayer("Pro", "+79998887766", PlayerType.VIP, admin);
            service.occupyComputer(vipPc.id(), vip.id(), admin);

            ConflictException ex = assertThrows(ConflictException.class,
                    () -> service.updatePlayer(vip.id(), "Pro", "+79998887766", PlayerType.REGULAR, admin));
            assertTrue(ex.getMessage().contains("VIP-компьютер"));
        }

        @Test
        @DisplayName("Пересадка на уже занятый ПК выбрасывает ConflictException и сохраняет исходный ПК занятым")
        void transferComputer_targetOccupied_shouldThrowConflictExceptionAndPreserveState() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse p1 = service.createPlayer("Gamer1", "+79991112233", PlayerType.REGULAR, alice);
            PlayerResponse p2 = service.createPlayer("Gamer2", "+79992223344", PlayerType.REGULAR, bob);

            service.occupyComputer(pc1.id(), p1.id(), alice);
            service.occupyComputer(pc2.id(), p2.id(), bob);

            assertThrows(ConflictException.class,
                    () -> service.transferComputer(pc1.id(), pc2.id(), p1.id(), alice));

            assertEquals(ComputerStatus.OCCUPIED, service.getComputer(pc1.id(), alice).status());
            assertEquals(p1.id(), service.getComputer(pc1.id(), alice).occupiedByPlayerId());
            assertEquals(p2.id(), service.getComputer(pc2.id(), bob).occupiedByPlayerId());
        }

        @Test
        @DisplayName("REGULAR игрок не может пересаживаться на VIP ПК")
        void transferComputer_regularToVip_shouldThrowConflictException() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse vipPc = service.createComputer("VIP-01", ComputerType.VIP, 300.0, admin);
            PlayerResponse regular = service.createPlayer("Regular", "+79991112233", PlayerType.REGULAR, alice);

            service.occupyComputer(pc1.id(), regular.id(), alice);

            assertThrows(ConflictException.class,
                    () -> service.transferComputer(pc1.id(), vipPc.id(), regular.id(), alice));

            assertEquals(ComputerStatus.OCCUPIED, service.getComputer(pc1.id(), alice).status());
            assertEquals(ComputerStatus.AVAILABLE, service.getComputer(vipPc.id(), alice).status());
        }

        @Test
        @DisplayName("Пересадка с ПК, который не занят данным игроком, выбрасывает ConflictException")
        void transferComputer_fromPcNotOccupiedByPlayer_shouldThrowConflictException() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse p1 = service.createPlayer("Gamer1", "+79991112233", PlayerType.REGULAR, alice);
            PlayerResponse p2 = service.createPlayer("Gamer2", "+79992223344", PlayerType.REGULAR, bob);

            service.occupyComputer(pc1.id(), p1.id(), alice);

            assertThrows(ConflictException.class,
                    () -> service.transferComputer(pc1.id(), pc2.id(), p2.id(), bob));
        }
    }

    @Nested
    @DisplayName("3. Граничные случаи и валидация (Boundary Conditions)")
    class BoundaryConditions {

        @Test
        @DisplayName("Пустое или null имя компьютера выбрасывает ValidationException")
        void createComputer_blankOrNullName_shouldThrowValidationException() {
            assertThrows(ValidationException.class, () -> service.createComputer("", ComputerType.STANDARD, 100.0, admin));
            assertThrows(ValidationException.class, () -> service.createComputer("   ", ComputerType.STANDARD, 100.0, admin));
            assertThrows(ValidationException.class, () -> service.createComputer(null, ComputerType.STANDARD, 100.0, admin));
        }

        @Test
        @DisplayName("Тариф <= 0 выбрасывает ValidationException")
        void createComputer_zeroOrNegativeRate_shouldThrowValidationException() {
            assertThrows(ValidationException.class, () -> service.createComputer("PC-01", ComputerType.STANDARD, 0.0, admin));
            assertThrows(ValidationException.class, () -> service.createComputer("PC-01", ComputerType.STANDARD, -10.0, admin));
            assertThrows(ValidationException.class, () -> service.createComputer("PC-01", ComputerType.STANDARD, null, admin));
            assertDoesNotThrow(() -> service.createComputer("PC-01", ComputerType.STANDARD, 0.01, admin));
        }

        @Test
        @DisplayName("Null тип компьютера выбрасывает ValidationException")
        void createComputer_nullType_shouldThrowValidationException() {
            assertThrows(ValidationException.class, () -> service.createComputer("PC-01", null, 100.0, admin));
        }

        @Test
        @DisplayName("Пустой или null никнейм игрока выбрасывает ValidationException")
        void createPlayer_blankOrNullNickname_shouldThrowValidationException() {
            assertThrows(ValidationException.class, () -> service.createPlayer("", "+7999", PlayerType.REGULAR, alice));
            assertThrows(ValidationException.class, () -> service.createPlayer("   ", "+7999", PlayerType.REGULAR, alice));
            assertThrows(ValidationException.class, () -> service.createPlayer(null, "+7999", PlayerType.REGULAR, alice));
        }

        @Test
        @DisplayName("Пустой или null телефон игрока выбрасывает ValidationException")
        void createPlayer_blankOrNullPhone_shouldThrowValidationException() {
            assertThrows(ValidationException.class, () -> service.createPlayer("Nick", "", PlayerType.REGULAR, alice));
            assertThrows(ValidationException.class, () -> service.createPlayer("Nick", "   ", PlayerType.REGULAR, alice));
            assertThrows(ValidationException.class, () -> service.createPlayer("Nick", null, PlayerType.REGULAR, alice));
        }

        @Test
        @DisplayName("Null тип игрока выбрасывает ValidationException")
        void createPlayer_nullType_shouldThrowValidationException() {
            assertThrows(ValidationException.class, () -> service.createPlayer("Nick", "+7999", null, alice));
        }

        @Test
        @DisplayName("Null ID при занятии или освобождении выбрасывает ValidationException")
        void occupyAndRelease_nullIds_shouldThrowValidationException() {
            assertThrows(ValidationException.class, () -> service.occupyComputer(null, 1L, alice));
            assertThrows(ValidationException.class, () -> service.occupyComputer(1L, null, alice));
            assertThrows(ValidationException.class, () -> service.releaseComputer(null, alice));
            assertThrows(ValidationException.class, () -> service.getComputer(null, alice));
            assertThrows(ValidationException.class, () -> service.getPlayer(null, alice));
            assertThrows(ValidationException.class, () -> service.deleteComputer(null, admin));
            assertThrows(ValidationException.class, () -> service.deletePlayer(null, alice));
            assertThrows(ValidationException.class, () -> service.transferComputer(1L, 1L, 1L, alice));
        }

        @Test
        @DisplayName("Обновление компьютера с сохранением своего имени не считается дубликатом")
        void updateComputer_sameName_shouldSucceed() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse updated = service.updateComputer(pc.id(), "PC-01", ComputerType.STANDARD, 150.0, admin);
            assertEquals(150.0, updated.hourlyRate());
        }

        @Test
        @DisplayName("Обновление игрока с сохранением своего телефона не считается дубликатом")
        void updatePlayer_samePhone_shouldSucceed() {
            PlayerResponse p = service.createPlayer("Gamer", "+79991112233", PlayerType.REGULAR, alice);
            PlayerResponse updated = service.updatePlayer(p.id(), "GamerNew", "+79991112233", PlayerType.REGULAR, alice);
            assertEquals("GamerNew", updated.nickname());
        }
    }

    @Nested
    @DisplayName("4. Изменения состояния ресурсов (Resource State Transitions)")
    class StateTransitions {

        @Test
        @DisplayName("Полный цикл переходов состояния: AVAILABLE -> OCCUPIED -> AVAILABLE -> MAINTENANCE -> AVAILABLE")
        void fullLifecycleStateTransitions() {
            ComputerResponse pc = service.createComputer("PC-LIFE", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse player = service.createPlayer("Tester", "+79990009988", PlayerType.REGULAR, alice);
            assertEquals(ComputerStatus.AVAILABLE, pc.status());

            ComputerResponse occupied = service.occupyComputer(pc.id(), player.id(), alice);
            assertEquals(ComputerStatus.OCCUPIED, occupied.status());
            assertEquals(player.id(), occupied.occupiedByPlayerId());

            ComputerResponse released = service.releaseComputer(pc.id(), alice);
            assertEquals(ComputerStatus.AVAILABLE, released.status());
            assertNull(released.occupiedByPlayerId());

            ComputerResponse maintenance = service.sendToMaintenance(pc.id(), admin);
            assertEquals(ComputerStatus.MAINTENANCE, maintenance.status());

            ComputerResponse backOnline = service.completeMaintenance(pc.id(), admin);
            assertEquals(ComputerStatus.AVAILABLE, backOnline.status());

            ComputerResponse occupiedAgain = service.occupyComputer(pc.id(), player.id(), alice);
            assertEquals(ComputerStatus.OCCUPIED, occupiedAgain.status());
        }

        @Test
        @DisplayName("Недопустимые переходы состояния блокируются")
        void invalidStateTransitions_shouldBeBlocked() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse player = service.createPlayer("Tester", "+79990009988", PlayerType.REGULAR, alice);

            assertThrows(ConflictException.class, () -> service.completeMaintenance(pc.id(), admin));
            assertThrows(ConflictException.class, () -> service.releaseComputer(pc.id(), admin));

            service.occupyComputer(pc.id(), player.id(), alice);
            assertThrows(ConflictException.class, () -> service.sendToMaintenance(pc.id(), admin));
            assertThrows(ConflictException.class, () -> service.deleteComputer(pc.id(), admin));

            service.releaseComputer(pc.id(), alice);
            service.sendToMaintenance(pc.id(), admin);
            assertThrows(ConflictException.class, () -> service.occupyComputer(pc.id(), player.id(), alice));
            assertThrows(ConflictException.class, () -> service.sendToMaintenance(pc.id(), admin));
            assertThrows(ConflictException.class, () -> service.releaseComputer(pc.id(), admin));
        }
    }

    @Nested
    @DisplayName("5. Управление доступом, роли и принадлежность ресурсов (Access Control)")
    class AccessControlRules {

        @Test
        @DisplayName("Обычный пользователь не может управлять компьютерами (CRUD и ТО), состояние не меняется")
        void userCannotManageComputers_andStateRemainsUnchanged() {
            ComputerResponse pc = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);

            assertThrows(ForbiddenException.class, () -> service.createComputer("PC-HACK", ComputerType.STANDARD, 50.0, alice));
            assertThrows(ForbiddenException.class, () -> service.updateComputer(pc.id(), "HACKED", ComputerType.VIP, 1.0, alice));
            assertThrows(ForbiddenException.class, () -> service.deleteComputer(pc.id(), alice));
            assertThrows(ForbiddenException.class, () -> service.sendToMaintenance(pc.id(), alice));
            assertThrows(ForbiddenException.class, () -> service.completeMaintenance(pc.id(), alice));

            ComputerResponse after = service.getComputer(pc.id(), admin);
            assertEquals("PC-01", after.name());
            assertEquals(ComputerType.STANDARD, after.type());
            assertEquals(100.0, after.hourlyRate());
            assertEquals(ComputerStatus.AVAILABLE, after.status());
            assertEquals(1, computerRepository.count());
        }

        @Test
        @DisplayName("Обычный пользователь не может создать VIP игрока или повысить свой статус до VIP")
        void userCannotAssignOrUpgradeToVip() {
            assertThrows(ForbiddenException.class,
                    () -> service.createPlayer("FakeVip", "+79991110001", PlayerType.VIP, alice));
            assertEquals(0, playerRepository.count());

            PlayerResponse regular = service.createPlayer("AliceReg", "+79991110002", PlayerType.REGULAR, alice);
            assertThrows(ForbiddenException.class,
                    () -> service.updatePlayer(regular.id(), "AliceReg", "+79991110002", PlayerType.VIP, alice));
            assertEquals(PlayerType.REGULAR, service.getPlayer(regular.id(), alice).type());
        }

        @Test
        @DisplayName("Изоляция профилей игроков: пользователь видит и изменяет только свои профили")
        void playerOwnershipIsolation() {
            PlayerResponse alicePlayer = service.createPlayer("AliceGamer", "+79991110011", PlayerType.REGULAR, alice);
            PlayerResponse bobPlayer = service.createPlayer("BobGamer", "+79992220022", PlayerType.REGULAR, bob);

            // Список игроков для alice содержит только её профиль
            List<PlayerResponse> aliceList = service.getPlayers(null, null, null, alice);
            assertEquals(1, aliceList.size());
            assertEquals(alicePlayer.id(), aliceList.get(0).id());

            // Администратор видит всех игроков
            assertEquals(2, service.getPlayers(null, null, null, admin).size());

            // Bob не может читать, обновлять или удалять профиль Alice
            assertThrows(ForbiddenException.class, () -> service.getPlayer(alicePlayer.id(), bob));
            assertThrows(ForbiddenException.class,
                    () -> service.updatePlayer(alicePlayer.id(), "Stolen", "+79993334455", PlayerType.REGULAR, bob));
            assertThrows(ForbiddenException.class, () -> service.deletePlayer(alicePlayer.id(), bob));

            // Профиль Alice не изменился
            PlayerResponse unchanged = service.getPlayer(alicePlayer.id(), alice);
            assertEquals("AliceGamer", unchanged.nickname());
            assertEquals("+79991110011", unchanged.phone());

            // Bob не может создать профиль с чужим ownerId
            assertThrows(ForbiddenException.class,
                    () -> service.createPlayer("Injected", "+79993330033", PlayerType.REGULAR, alice.userId(), bob));
            assertEquals(2, playerRepository.count());
            assertNotNull(bobPlayer.id());
        }

        @Test
        @DisplayName("Защита от IDOR при occupy/release/transfer и маскирование телефона чужого игрока")
        void computerBookingOwnershipAndPrivacy() {
            ComputerResponse pc1 = service.createComputer("PC-01", ComputerType.STANDARD, 100.0, admin);
            ComputerResponse pc2 = service.createComputer("PC-02", ComputerType.STANDARD, 100.0, admin);
            PlayerResponse alicePlayer = service.createPlayer("AliceGamer", "+79991110011", PlayerType.REGULAR, alice);

            // Bob не может занять компьютер от лица профиля Alice
            assertThrows(ForbiddenException.class, () -> service.occupyComputer(pc1.id(), alicePlayer.id(), bob));
            assertEquals(ComputerStatus.AVAILABLE, service.getComputer(pc1.id(), admin).status());

            // Alice занимает компьютер
            service.occupyComputer(pc1.id(), alicePlayer.id(), alice);

            // Bob видит компьютер занятым, но телефон Alice скрыт; Alice и Admin видят телефон
            ComputerResponse viewAsBob = service.getComputer(pc1.id(), bob);
            assertEquals(ComputerStatus.OCCUPIED, viewAsBob.status());
            assertEquals("AliceGamer", viewAsBob.occupiedByPlayer().nickname());
            assertNull(viewAsBob.occupiedByPlayer().phone());

            assertEquals("+79991110011", service.getComputer(pc1.id(), alice).occupiedByPlayer().phone());
            assertEquals("+79991110011", service.getComputer(pc1.id(), admin).occupiedByPlayer().phone());

            // Bob не может освободить или пересадить компьютер Alice
            assertThrows(ForbiddenException.class, () -> service.releaseComputer(pc1.id(), bob));
            assertThrows(ForbiddenException.class, () -> service.transferComputer(pc1.id(), pc2.id(), alicePlayer.id(), bob));
            assertEquals(ComputerStatus.OCCUPIED, service.getComputer(pc1.id(), admin).status());
            assertEquals(alicePlayer.id(), service.getComputer(pc1.id(), admin).occupiedByPlayerId());

            // Администратор может принудительно освободить любой компьютер
            ComputerResponse releasedByAdmin = service.releaseComputer(pc1.id(), admin);
            assertEquals(ComputerStatus.AVAILABLE, releasedByAdmin.status());
        }

        @Test
        @DisplayName("Ранее созданный профиль игрока без владельца (owner=null) закрыт для USER и доступен ADMIN с перепривязкой")
        void legacyPlayerWithoutOwner_onlyAccessibleToAdminUntilAssigned() {
            Player legacy = playerRepository.save(new Player(null, "LegacyHero", "+79990001234", PlayerType.REGULAR, null));
            ComputerResponse pc = service.createComputer("PC-LEG", ComputerType.STANDARD, 100.0, admin);

            // Обычный пользователь не видит и не может управлять профилем без владельца
            assertTrue(service.getPlayers(null, null, null, alice).isEmpty());
            assertThrows(ForbiddenException.class, () -> service.getPlayer(legacy.getId(), alice));
            assertThrows(ForbiddenException.class, () -> service.updatePlayer(legacy.getId(), "Stolen", "+79990001234", PlayerType.REGULAR, alice));
            assertThrows(ForbiddenException.class, () -> service.deletePlayer(legacy.getId(), alice));
            assertThrows(ForbiddenException.class, () -> service.occupyComputer(pc.id(), legacy.getId(), alice));

            // Администратор видит профиль и может привязать его к Alice
            PlayerResponse seenByAdmin = service.getPlayer(legacy.getId(), admin);
            assertNull(seenByAdmin.ownerId());

            PlayerResponse assigned = service.updatePlayer(
                    legacy.getId(), "LegacyHero", "+79990001234", PlayerType.REGULAR, alice.userId(), admin);
            assertEquals(alice.userId(), assigned.ownerId());
            assertEquals("alice", assigned.ownerUsername());

            // После привязки Alice получает доступ, а Bob — по-прежнему нет
            assertEquals("LegacyHero", service.getPlayer(legacy.getId(), alice).nickname());
            assertThrows(ForbiddenException.class, () -> service.getPlayer(legacy.getId(), bob));
        }
    }
}
