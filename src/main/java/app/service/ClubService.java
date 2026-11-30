package app.service;

import app.domain.ConflictException;
import app.domain.Model.Computer;
import app.domain.Model.ComputerStatus;
import app.domain.Model.ComputerType;
import app.domain.Model.Player;
import app.domain.Model.PlayerType;
import app.domain.NotFoundException;
import app.domain.ValidationException;
import app.dto.ComputerResponse;
import app.dto.PlayerResponse;
import app.repository.ComputerRepository;
import app.repository.PlayerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ClubService {

    private final ComputerRepository computerRepository;
    private final PlayerRepository playerRepository;

    public ClubService(ComputerRepository computerRepository, PlayerRepository playerRepository) {
        this.computerRepository = computerRepository;
        this.playerRepository = playerRepository;
    }

    // --- Управление компьютерами ---

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse createComputer(String name, ComputerType type, Double hourlyRate) {
        return createComputer(name, type, hourlyRate, null, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse createComputer(String name, ComputerType type, Double hourlyRate, String ipAddress, String specs) {
        validateComputer(name, type, hourlyRate);
        if (computerRepository.findByName(name).isPresent()) {
            throw new ConflictException("Компьютер с именем '" + name.trim() + "' уже существует в Zombie Playa");
        }
        String normalizedIp = (ipAddress != null && !ipAddress.isBlank()) ? ipAddress.trim() : null;
        if (normalizedIp != null && computerRepository.findByIpAddress(normalizedIp).isPresent()) {
            throw new ConflictException("Компьютер с IP-адресом '" + normalizedIp + "' уже существует в Zombie Playa");
        }
        Computer computer = new Computer(null, name.trim(), type, hourlyRate, normalizedIp, specs);
        Computer saved = computerRepository.save(computer);
        return ComputerResponse.from(saved);
    }

    public ComputerResponse getComputer(Long id) {
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        return ComputerResponse.from(findComputerOrThrow(id));
    }

    public List<ComputerResponse> getComputers(ComputerType type, ComputerStatus status, Double maxRate) {
        return computerRepository.findAllWithPlayer().stream()
                .filter(c -> type == null || c.getType() == type)
                .filter(c -> status == null || c.getStatus() == status)
                .filter(c -> maxRate == null || c.getHourlyRate() <= maxRate)
                .map(ComputerResponse::from)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse updateComputer(Long id, String name, ComputerType type, Double hourlyRate) {
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        validateComputer(name, type, hourlyRate);
        Computer pc = findComputerOrThrow(id);

        if (pc.getStatus() == ComputerStatus.OCCUPIED && pc.getType() != type) {
            throw new ConflictException("Нельзя изменить категорию компьютера, пока он занят игроком");
        }

        if (!pc.getName().equalsIgnoreCase(name.trim()) && computerRepository.findByName(name).isPresent()) {
            throw new ConflictException("Компьютер с именем '" + name.trim() + "' уже существует");
        }

        pc.setName(name.trim());
        pc.setType(type);
        pc.setHourlyRate(hourlyRate);
        return ComputerResponse.from(computerRepository.save(pc));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteComputer(Long id) {
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        Computer pc = findComputerOrThrow(id);
        if (pc.getStatus() == ComputerStatus.OCCUPIED) {
            throw new ConflictException("Невозможно удалить компьютер " + id + ": за ним сейчас играет гость");
        }
        computerRepository.deleteById(id);
    }

    // --- Доменные операции: занять, освободить, переместить (транзакция над 2+ ресурсами), ТО ---

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse occupyComputer(Long computerId, Long playerId) {
        if (computerId == null || playerId == null) {
            throw new ValidationException("Параметры computerId и playerId обязательны");
        }
        Computer computer = findComputerOrThrow(computerId);
        Player player = findPlayerOrThrow(playerId);

        if (computer.getStatus() == ComputerStatus.OCCUPIED) {
            throw new ConflictException("Компьютер '" + computer.getName() + "' уже занят другим игроком");
        }
        if (computer.getStatus() == ComputerStatus.MAINTENANCE) {
            throw new ConflictException("Компьютер '" + computer.getName() + "' временно на техобслуживании");
        }

        if (player.getOccupiedComputerIds().size() >= player.getMaxComputers()) {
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

        return ComputerResponse.from(computer);
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse releaseComputer(Long computerId) {
        if (computerId == null) {
            throw new ValidationException("computerId обязателен");
        }
        Computer computer = findComputerOrThrow(computerId);
        if (computer.getStatus() != ComputerStatus.OCCUPIED) {
            throw new ConflictException("Компьютер '" + computer.getName() + "' не занят");
        }

        Player player = computer.getOccupiedBy();
        if (player == null && computer.getOccupiedByPlayerId() != null) {
            player = playerRepository.findById(computer.getOccupiedByPlayerId()).orElse(null);
        }

        if (player != null) {
            player.removeOccupiedComputer(computer);
            player.removeOccupiedComputerId(computerId);
            playerRepository.save(player);
        }

        computer.setStatus(ComputerStatus.AVAILABLE);
        computer.setOccupiedBy(null);
        return ComputerResponse.from(computerRepository.save(computer));
    }

    /**
     * Атомарная операция над несколькими связанными объектами (Требование 3):
     * Пересадка игрока с одного компьютера на другой.
     * Если на любом этапе возникает ошибка, транзакция целиком откатывается —
     * освобождение исходного компьютера не сохраняется.
     */
    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse transferComputer(Long fromComputerId, Long toComputerId, Long playerId) {
        if (fromComputerId == null || toComputerId == null || playerId == null) {
            throw new ValidationException("Параметры fromComputerId, toComputerId и playerId обязательны");
        }
        if (fromComputerId.equals(toComputerId)) {
            throw new ValidationException("Исходный и целевой компьютеры не могут совпадать");
        }

        Computer fromComputer = findComputerOrThrow(fromComputerId);
        Computer toComputer = findComputerOrThrow(toComputerId);
        Player player = findPlayerOrThrow(playerId);

        if (fromComputer.getStatus() != ComputerStatus.OCCUPIED || !Objects.equals(fromComputer.getOccupiedByPlayerId(), playerId)) {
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
        player.removeOccupiedComputerId(fromComputerId);
        computerRepository.save(fromComputer);

        // 2. Занимаем целевой компьютер
        toComputer.setStatus(ComputerStatus.OCCUPIED);
        toComputer.setOccupiedBy(player);
        player.addOccupiedComputer(toComputer);
        computerRepository.save(toComputer);

        // 3. Сохраняем обновленного игрока
        playerRepository.save(player);

        return ComputerResponse.from(toComputer);
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse sendToMaintenance(Long id) {
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        Computer pc = findComputerOrThrow(id);
        if (pc.getStatus() == ComputerStatus.OCCUPIED) {
            throw new ConflictException("Нельзя отправить компьютер на обслуживание: за ним идет игра");
        }
        if (pc.getStatus() == ComputerStatus.MAINTENANCE) {
            throw new ConflictException("Компьютер уже находится на обслуживании");
        }
        pc.setStatus(ComputerStatus.MAINTENANCE);
        return ComputerResponse.from(computerRepository.save(pc));
    }

    @Transactional(rollbackFor = Exception.class)
    public ComputerResponse completeMaintenance(Long id) {
        if (id == null) {
            throw new ValidationException("Идентификатор компьютера обязателен");
        }
        Computer pc = findComputerOrThrow(id);
        if (pc.getStatus() != ComputerStatus.MAINTENANCE) {
            throw new ConflictException("Компьютер не находится на обслуживании");
        }
        pc.setStatus(ComputerStatus.AVAILABLE);
        return ComputerResponse.from(computerRepository.save(pc));
    }

    // --- Управление игроками ---

    @Transactional(rollbackFor = Exception.class)
    public PlayerResponse createPlayer(String nickname, String phone, PlayerType type) {
        validatePlayer(nickname, phone, type);
        if (playerRepository.findByNickname(nickname).isPresent()) {
            throw new ConflictException("Игрок с никнеймом '" + nickname.trim() + "' уже зарегистрирован в клубе");
        }
        if (playerRepository.findByPhone(phone).isPresent()) {
            throw new ConflictException("Игрок с номером телефона '" + phone.trim() + "' уже зарегистрирован в клубе");
        }
        Player saved = playerRepository.save(new Player(null, nickname.trim(), phone.trim(), type));
        return PlayerResponse.from(saved);
    }

    public PlayerResponse getPlayer(Long id) {
        if (id == null) {
            throw new ValidationException("Идентификатор игрока обязателен");
        }
        return PlayerResponse.from(findPlayerOrThrow(id));
    }

    public List<PlayerResponse> getPlayers(PlayerType type, Boolean hasActiveComputers, String search) {
        return playerRepository.findAllWithComputers().stream()
                .filter(p -> type == null || p.getType() == type)
                .filter(p -> hasActiveComputers == null || p.hasActiveComputers() == hasActiveComputers)
                .filter(p -> search == null || searchMatches(p, search))
                .map(PlayerResponse::from)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public PlayerResponse updatePlayer(Long id, String nickname, String phone, PlayerType type) {
        if (id == null) {
            throw new ValidationException("Идентификатор игрока обязателен");
        }
        validatePlayer(nickname, phone, type);
        Player player = findPlayerOrThrow(id);

        if (!player.getNickname().equalsIgnoreCase(nickname.trim()) && playerRepository.findByNickname(nickname).isPresent()) {
            throw new ConflictException("Игрок с никнеймом '" + nickname.trim() + "' уже зарегистрирован");
        }
        if (!player.getPhone().equalsIgnoreCase(phone.trim()) && playerRepository.findByPhone(phone).isPresent()) {
            throw new ConflictException("Игрок с телефоном '" + phone.trim() + "' уже зарегистрирован");
        }

        // Проверка при понижении статуса с VIP до REGULAR
        if (player.getType() == PlayerType.VIP && type == PlayerType.REGULAR) {
            if (player.getOccupiedComputerIds().size() > 1) {
                throw new ConflictException("Нельзя перевести игрока в REGULAR: у него занято "
                        + player.getOccupiedComputerIds().size() + " компьютеров (максимум для REGULAR — 1)");
            }
            for (Long pcId : player.getOccupiedComputerIds()) {
                Computer pc = computerRepository.findById(pcId).orElse(null);
                if (pc != null && pc.getType() == ComputerType.VIP) {
                    throw new ConflictException("Нельзя перевести игрока в REGULAR: он сейчас занимает VIP-компьютер");
                }
            }
        }

        player.setNickname(nickname.trim());
        player.setPhone(phone.trim());
        player.setType(type);
        return PlayerResponse.from(playerRepository.save(player));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deletePlayer(Long id) {
        if (id == null) {
            throw new ValidationException("Идентификатор игрока обязателен");
        }
        Player player = findPlayerOrThrow(id);
        if (player.hasActiveComputers()) {
            throw new ConflictException("Нельзя удалить профиль игрока " + id + ": он сейчас занимает компьютеры");
        }
        playerRepository.deleteById(id);
    }

    // --- Вспомогательные методы ---

    private Computer findComputerOrThrow(Long id) {
        return computerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Компьютер", id));
    }

    private Player findPlayerOrThrow(Long id) {
        return playerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Игрок", id));
    }

    // --- Валидация данных ---

    private void validateComputer(String name, ComputerType type, Double rate) {
        if (name == null || name.isBlank()) throw new ValidationException("Имя компьютера обязательно");
        if (type == null) throw new ValidationException("Тип компьютера обязателен (STANDARD, VIP)");
        if (rate == null || rate <= 0) throw new ValidationException("Почасовой тариф должен быть > 0");
    }

    private void validatePlayer(String nick, String phone, PlayerType type) {
        if (nick == null || nick.isBlank()) throw new ValidationException("Никнейм игрока обязателен");
        if (phone == null || phone.isBlank()) throw new ValidationException("Телефон игрока обязателен");
        if (type == null) throw new ValidationException("Тип игрока обязателен (REGULAR, VIP)");
    }

    private boolean searchMatches(Player p, String query) {
        String q = query.trim().toLowerCase();
        return p.getNickname().toLowerCase().contains(q) || p.getPhone().contains(q);
    }
}
