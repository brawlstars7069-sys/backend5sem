package app.service;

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
import app.domain.ValidationException;
import app.dto.ComputerResponse;
import app.dto.PlayerResponse;
import app.repository.ComputerRepository;
import app.repository.PlayerRepository;
import app.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ClubService {

    private final ComputerRepository computerRepository;
    private final PlayerRepository playerRepository;
    private final UserRepository userRepository;

    public ClubService(ComputerRepository computerRepository,
                       PlayerRepository playerRepository,
                       UserRepository userRepository) {
        this.computerRepository = computerRepository;
        this.playerRepository = playerRepository;
        this.userRepository = userRepository;
    }

    // --- Управление компьютерами (CRUD и ТО — только администратор) ---

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse createComputer(String name, ComputerType type, Double hourlyRate, Actor actor) {
        return createComputer(name, type, hourlyRate, null, null, actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse createComputer(String name, ComputerType type, Double hourlyRate,
                                           String ipAddress, String specs, Actor actor) {
        requireAdmin(actor);
        String normalizedIp = normalizeOptional(ipAddress);
        String normalizedSpecs = normalizeOptional(specs);
        validateComputer(name, type, hourlyRate, normalizedIp, normalizedSpecs);

        if (computerRepository.findByName(name).isPresent()) {
            throw new ConflictException("Компьютер с именем '" + name.trim() + "' уже существует в Zombie Playa");
        }
        if (normalizedIp != null && computerRepository.findByIpAddress(normalizedIp).isPresent()) {
            throw new ConflictException("Компьютер с IP-адресом '" + normalizedIp + "' уже существует в Zombie Playa");
        }
        Computer computer = new Computer(null, name.trim(), type, hourlyRate, normalizedIp, normalizedSpecs);
        Computer saved = computerRepository.save(computer);
        return ComputerResponse.from(saved, actor);
    }

    public ComputerResponse getComputer(Long id, Actor actor) {
        requireActor(actor);
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        Computer pc = computerRepository.findByIdWithPlayer(id)
                .orElseThrow(() -> new NotFoundException("Компьютер", id));
        return ComputerResponse.from(pc, actor);
    }

    public List<ComputerResponse> getComputers(ComputerType type, ComputerStatus status, Double maxRate, Actor actor) {
        requireActor(actor);
        return computerRepository.findFiltered(type, status, maxRate).stream()
                .map(c -> ComputerResponse.from(c, actor))
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse updateComputer(Long id, String name, ComputerType type, Double hourlyRate, Actor actor) {
        return updateComputer(id, name, type, hourlyRate, null, null, actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse updateComputer(Long id, String name, ComputerType type, Double hourlyRate,
                                           String ipAddress, String specs, Actor actor) {
        requireAdmin(actor);
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        String normalizedIp = normalizeOptional(ipAddress);
        String normalizedSpecs = normalizeOptional(specs);
        validateComputer(name, type, hourlyRate, normalizedIp, normalizedSpecs);

        Computer pc = findComputerForUpdateOrThrow(id);

        if (pc.getStatus() == ComputerStatus.OCCUPIED && pc.getType() != type) {
            throw new ConflictException("Нельзя изменить категорию компьютера, пока он занят игроком");
        }

        if (!pc.getName().equalsIgnoreCase(name.trim()) && computerRepository.findByName(name).isPresent()) {
            throw new ConflictException("Компьютер с именем '" + name.trim() + "' уже существует");
        }
        if (normalizedIp != null && !Objects.equals(pc.getIpAddress(), normalizedIp)
                && computerRepository.findByIpAddress(normalizedIp).isPresent()) {
            throw new ConflictException("Компьютер с IP-адресом '" + normalizedIp + "' уже существует");
        }

        pc.setName(name.trim());
        pc.setType(type);
        pc.setHourlyRate(hourlyRate);
        pc.setIpAddress(normalizedIp);
        pc.setSpecs(normalizedSpecs);
        return ComputerResponse.from(computerRepository.save(pc), actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteComputer(Long id, Actor actor) {
        requireAdmin(actor);
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        Computer pc = findComputerForUpdateOrThrow(id);
        if (pc.getStatus() == ComputerStatus.OCCUPIED) {
            throw new ConflictException("Невозможно удалить компьютер " + id + ": за ним сейчас играет гость");
        }
        computerRepository.deleteById(id);
    }

    // --- Доменные операции: занять, освободить, пересадить, ТО ---

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse occupyComputer(Long computerId, Long playerId, Actor actor) {
        requireActor(actor);
        if (computerId == null || playerId == null) {
            throw new ValidationException("Параметры computerId и playerId обязательны");
        }

        // Строгий порядок блокировок (Player -> Computer) исключает взаимоблокировки (deadlock)
        Player player = findPlayerForUpdateOrThrow(playerId);
        requireOwnerOrAdmin(player, actor);

        Computer computer = findComputerForUpdateOrThrow(computerId);

        if (computer.getStatus() == ComputerStatus.OCCUPIED) {
            throw new ConflictException("Компьютер '" + computer.getName() + "' уже занят другим игроком");
        }
        if (computer.getStatus() == ComputerStatus.MAINTENANCE) {
            throw new ConflictException("Компьютер '" + computer.getName() + "' временно на техобслуживании");
        }

        List<Computer> activeComputers = computerRepository.findByOccupiedById(playerId);
        if (activeComputers.size() >= player.getMaxComputers()) {
            throw new ConflictException("Игрок типа " + player.getType() + " исчерпал лимит мест (максимум "
                    + player.getMaxComputers() + ")");
        }

        if (!player.canAccess(computer.getType())) {
            throw new ConflictException("Игрок типа " + player.getType() + " не имеет доступа к компьютерам категории "
                    + computer.getType() + ". Обычным гостям доступны только компьютеры STANDARD");
        }

        computer.setStatus(ComputerStatus.OCCUPIED);
        computer.setOccupiedBy(player);
        computerRepository.save(computer);

        player.addOccupiedComputer(computer);
        playerRepository.save(player);

        return ComputerResponse.from(computer, actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse releaseComputer(Long computerId, Actor actor) {
        requireActor(actor);
        if (computerId == null) {
            throw new ValidationException("computerId обязателен");
        }

        Computer computer = findComputerForUpdateOrThrow(computerId);
        if (computer.getStatus() != ComputerStatus.OCCUPIED) {
            throw new ConflictException("Компьютер '" + computer.getName() + "' не занят");
        }

        Player player = computer.getOccupiedBy();
        if (player != null) {
            requireOwnerOrAdmin(player, actor);
            player.removeOccupiedComputer(computer);
            playerRepository.save(player);
        } else {
            requireAdmin(actor);
        }

        computer.setStatus(ComputerStatus.AVAILABLE);
        computer.setOccupiedBy(null);
        return ComputerResponse.from(computerRepository.save(computer), actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse transferComputer(Long fromComputerId, Long toComputerId, Long playerId, Actor actor) {
        requireActor(actor);
        if (fromComputerId == null || toComputerId == null || playerId == null) {
            throw new ValidationException("Параметры fromComputerId, toComputerId и playerId обязательны");
        }
        if (fromComputerId.equals(toComputerId)) {
            throw new ValidationException("Исходный и целевой компьютеры не могут совпадать");
        }

        // Порядок блокировок: Player, затем Computer с меньшим ID, затем Computer с большим ID
        Player player = findPlayerForUpdateOrThrow(playerId);
        requireOwnerOrAdmin(player, actor);

        Long firstId = Math.min(fromComputerId, toComputerId);
        Long secondId = Math.max(fromComputerId, toComputerId);
        Computer first = findComputerForUpdateOrThrow(firstId);
        Computer second = findComputerForUpdateOrThrow(secondId);

        Computer fromComputer = fromComputerId.equals(firstId) ? first : second;
        Computer toComputer = toComputerId.equals(firstId) ? first : second;

        if (fromComputer.getStatus() != ComputerStatus.OCCUPIED
                || !Objects.equals(fromComputer.getOccupiedByPlayerId(), playerId)) {
            throw new ConflictException("Компьютер '" + fromComputer.getName() + "' не занят игроком с ID " + playerId);
        }

        if (toComputer.getStatus() == ComputerStatus.OCCUPIED) {
            throw new ConflictException("Целевой компьютер '" + toComputer.getName() + "' уже занят другим игроком");
        }
        if (toComputer.getStatus() == ComputerStatus.MAINTENANCE) {
            throw new ConflictException("Целевой компьютер '" + toComputer.getName() + "' находится на техобслуживании");
        }
        if (!player.canAccess(toComputer.getType())) {
            throw new ConflictException("Игрок типа " + player.getType() + " не имеет доступа к категории " + toComputer.getType());
        }

        // 1. Освобождаем исходный компьютер
        fromComputer.setStatus(ComputerStatus.AVAILABLE);
        fromComputer.setOccupiedBy(null);
        player.removeOccupiedComputer(fromComputer);
        computerRepository.save(fromComputer);

        // 2. Занимаем целевой компьютер
        toComputer.setStatus(ComputerStatus.OCCUPIED);
        toComputer.setOccupiedBy(player);
        player.addOccupiedComputer(toComputer);
        computerRepository.save(toComputer);

        // 3. Сохраняем обновлённого игрока
        playerRepository.save(player);

        return ComputerResponse.from(toComputer, actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse sendToMaintenance(Long id, Actor actor) {
        requireAdmin(actor);
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        Computer pc = findComputerForUpdateOrThrow(id);
        if (pc.getStatus() == ComputerStatus.OCCUPIED) {
            throw new ConflictException("Нельзя отправить компьютер на обслуживание: за ним идет игра");
        }
        if (pc.getStatus() == ComputerStatus.MAINTENANCE) {
            throw new ConflictException("Компьютер уже находится на обслуживании");
        }
        pc.setStatus(ComputerStatus.MAINTENANCE);
        return ComputerResponse.from(computerRepository.save(pc), actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse completeMaintenance(Long id, Actor actor) {
        requireAdmin(actor);
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        Computer pc = findComputerForUpdateOrThrow(id);
        if (pc.getStatus() != ComputerStatus.MAINTENANCE) {
            throw new ConflictException("Компьютер не находится на обслуживании");
        }
        pc.setStatus(ComputerStatus.AVAILABLE);
        return ComputerResponse.from(computerRepository.save(pc), actor);
    }

    // --- Управление профилями игроков (с учётом владельца и ролей) ---

    @Transactional(rollbackFor = Exception.class)
    public PlayerResponse createPlayer(String nickname, String phone, PlayerType type, Actor actor) {
        return createPlayer(nickname, phone, type, null, actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public PlayerResponse createPlayer(String nickname, String phone, PlayerType type, Long ownerId, Actor actor) {
        requireActor(actor);
        validatePlayer(nickname, phone, type);

        if (!actor.isAdmin() && type == PlayerType.VIP) {
            throw new ForbiddenException("Только администратор может создавать игроков со статусом VIP");
        }
        if (!actor.isAdmin() && ownerId != null && !Objects.equals(ownerId, actor.userId())) {
            throw new ForbiddenException("Нельзя создать профиль игрока для другого пользователя");
        }

        Long targetOwnerId = (actor.isAdmin() && ownerId != null) ? ownerId : actor.userId();
        UserAccount owner = userRepository.findById(targetOwnerId)
                .orElseThrow(() -> new NotFoundException("Пользователь", targetOwnerId));

        if (playerRepository.findByNickname(nickname).isPresent()) {
            throw new ConflictException("Игрок с никнеймом '" + nickname.trim() + "' уже зарегистрирован в клубе");
        }
        if (playerRepository.findByPhone(phone).isPresent()) {
            throw new ConflictException("Игрок с номером телефона '" + phone.trim() + "' уже зарегистрирован в клубе");
        }

        Player saved = playerRepository.save(new Player(null, nickname.trim(), phone.trim(), type, owner));
        return PlayerResponse.from(saved);
    }

    public PlayerResponse getPlayer(Long id, Actor actor) {
        requireActor(actor);
        if (id == null) {
            throw new ValidationException("Идентификатор игрока обязателен");
        }
        Player player = playerRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new NotFoundException("Игрок", id));
        requireOwnerOrAdmin(player, actor);
        return PlayerResponse.from(player);
    }

    public List<PlayerResponse> getPlayers(PlayerType type, Boolean hasActiveComputers, String search, Actor actor) {
        requireActor(actor);
        List<Player> players = actor.isAdmin()
                ? playerRepository.findFilteredWithComputers(type, hasActiveComputers, search)
                : playerRepository.findFilteredByOwnerIdWithComputers(actor.userId(), type, hasActiveComputers, search);

        return players.stream()
                .map(PlayerResponse::from)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public PlayerResponse updatePlayer(Long id, String nickname, String phone, PlayerType type, Actor actor) {
        return updatePlayer(id, nickname, phone, type, null, actor);
    }

    @Transactional(rollbackFor = Exception.class)
    public PlayerResponse updatePlayer(Long id, String nickname, String phone, PlayerType type, Long ownerId, Actor actor) {
        requireActor(actor);
        if (id == null) {
            throw new ValidationException("Идентификатор игрока обязателен");
        }
        validatePlayer(nickname, phone, type);

        Player player = findPlayerForUpdateOrThrow(id);
        requireOwnerOrAdmin(player, actor);

        if (!actor.isAdmin() && player.getType() != type && type == PlayerType.VIP) {
            throw new ForbiddenException("Только администратор может повысить статус игрока до VIP");
        }
        if (!actor.isAdmin() && ownerId != null && !Objects.equals(ownerId, actor.userId())) {
            throw new ForbiddenException("Нельзя передать профиль игрока другому пользователю");
        }

        if (!player.getNickname().equalsIgnoreCase(nickname.trim()) && playerRepository.findByNickname(nickname).isPresent()) {
            throw new ConflictException("Игрок с никнеймом '" + nickname.trim() + "' уже зарегистрирован");
        }
        if (!player.getPhone().equals(phone.trim()) && playerRepository.findByPhone(phone).isPresent()) {
            throw new ConflictException("Игрок с телефоном '" + phone.trim() + "' уже зарегистрирован");
        }

        if (player.getType() == PlayerType.VIP && type == PlayerType.REGULAR) {
            List<Computer> activeComputers = computerRepository.findByOccupiedById(id);
            if (activeComputers.size() > 1) {
                throw new ConflictException("Нельзя перевести игрока в REGULAR: у него занято "
                        + activeComputers.size() + " компьютеров (максимум для REGULAR — 1)");
            }
            for (Computer pc : activeComputers) {
                if (pc.getType() == ComputerType.VIP) {
                    throw new ConflictException("Нельзя перевести игрока в REGULAR: он сейчас занимает VIP-компьютер");
                }
            }
        }

        if (actor.isAdmin() && ownerId != null) {
            UserAccount newOwner = userRepository.findById(ownerId)
                    .orElseThrow(() -> new NotFoundException("Пользователь", ownerId));
            player.setOwner(newOwner);
        }

        player.setNickname(nickname.trim());
        player.setPhone(phone.trim());
        player.setType(type);
        return PlayerResponse.from(playerRepository.save(player));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deletePlayer(Long id, Actor actor) {
        requireActor(actor);
        if (id == null) {
            throw new ValidationException("Идентификатор игрока обязателен");
        }
        Player player = findPlayerForUpdateOrThrow(id);
        requireOwnerOrAdmin(player, actor);

        if (!computerRepository.findByOccupiedById(id).isEmpty()) {
            throw new ConflictException("Нельзя удалить профиль игрока " + id + ": он сейчас занимает компьютеры");
        }
        playerRepository.deleteById(id);
    }

    // --- Проверки прав доступа ---

    private void requireActor(Actor actor) {
        if (actor == null) {
            throw new ForbiddenException("Требуется аутентификация");
        }
    }

    private void requireAdmin(Actor actor) {
        if (actor == null || !actor.isAdmin()) {
            throw new ForbiddenException("Операция доступна только администратору");
        }
    }

    private void requireOwnerOrAdmin(Player player, Actor actor) {
        if (actor.isAdmin()) {
            return;
        }
        if (player.getOwnerId() == null || !Objects.equals(player.getOwnerId(), actor.userId())) {
            throw new ForbiddenException("Нет доступа к профилю игрока другого пользователя");
        }
    }

    // --- Поиск с блокировкой ---

    private Computer findComputerForUpdateOrThrow(Long id) {
        return computerRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Компьютер", id));
    }

    private Player findPlayerForUpdateOrThrow(Long id) {
        return playerRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Игрок", id));
    }

    // --- Валидация ---

    private void validateComputer(String name, ComputerType type, Double rate, String ipAddress, String specs) {
        if (name == null || name.isBlank()) throw new ValidationException("Имя компьютера обязательно");
        if (name.trim().length() > 100) throw new ValidationException("Имя компьютера не должно превышать 100 символов");
        if (type == null) throw new ValidationException("Тип компьютера обязателен (STANDARD, VIP)");
        if (rate == null || rate <= 0) throw new ValidationException("Почасовой тариф должен быть > 0");
        if (ipAddress != null && ipAddress.length() > 45) {
            throw new ValidationException("IP-адрес не должен превышать 45 символов");
        }
        if (specs != null && specs.length() > 255) {
            throw new ValidationException("Характеристики не должны превышать 255 символов");
        }
    }

    private void validatePlayer(String nick, String phone, PlayerType type) {
        if (nick == null || nick.isBlank()) throw new ValidationException("Никнейм игрока обязателен");
        if (nick.trim().length() > 100) throw new ValidationException("Никнейм не должен превышать 100 символов");
        if (phone == null || phone.isBlank()) throw new ValidationException("Телефон игрока обязателен");
        if (phone.trim().length() > 50) throw new ValidationException("Телефон не должен превышать 50 символов");
        if (type == null) throw new ValidationException("Тип игрока обязателен (REGULAR, VIP)");
    }

    private String normalizeOptional(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : null;
    }
}
