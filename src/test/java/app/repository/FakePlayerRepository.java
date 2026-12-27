package app.repository;

import app.domain.Player;
import app.domain.PlayerType;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class FakePlayerRepository implements PlayerRepository {

    private final Map<Long, Player> players = new HashMap<>();
    private long nextId = 1;

    @Override
    public Player save(Player player) {
        if (player.getId() == null) {
            player.setId(nextId++);
        }
        players.put(player.getId(), player);
        return player;
    }

    @Override
    public Optional<Player> findById(Long id) {
        if (id == null) return Optional.empty();
        return Optional.ofNullable(players.get(id));
    }

    @Override
    public Optional<Player> findByIdWithDetails(Long id) {
        return findById(id);
    }

    @Override
    public Optional<Player> findByIdForUpdate(Long id) {
        return findById(id);
    }

    @Override
    public List<Player> findAll() {
        return players.values().stream()
                .sorted(Comparator.comparing(Player::getId))
                .toList();
    }

    @Override
    public List<Player> findAllWithComputers() {
        return findAll();
    }

    @Override
    public List<Player> findAllByOwnerIdWithComputers(Long ownerId) {
        if (ownerId == null) return List.of();
        return players.values().stream()
                .filter(p -> Objects.equals(p.getOwnerId(), ownerId))
                .sorted(Comparator.comparing(Player::getId))
                .toList();
    }

    @Override
    public List<Player> findFilteredWithComputers(PlayerType type, Boolean hasActiveComputers, String search) {
        return filterPlayers(findAll(), type, hasActiveComputers, search);
    }

    @Override
    public List<Player> findFilteredByOwnerIdWithComputers(Long ownerId, PlayerType type, Boolean hasActiveComputers, String search) {
        return filterPlayers(findAllByOwnerIdWithComputers(ownerId), type, hasActiveComputers, search);
    }

    private List<Player> filterPlayers(List<Player> source, PlayerType type, Boolean hasActiveComputers, String search) {
        String q = (search != null && !search.isBlank()) ? search.trim().toLowerCase(Locale.ROOT) : null;
        return source.stream()
                .filter(p -> type == null || p.getType() == type)
                .filter(p -> hasActiveComputers == null || p.hasActiveComputers() == hasActiveComputers)
                .filter(p -> q == null
                        || p.getNickname().toLowerCase(Locale.ROOT).contains(q)
                        || p.getPhone().toLowerCase(Locale.ROOT).contains(q))
                .toList();
    }

    @Override
    public Optional<Player> findByPhone(String phone) {
        if (phone == null) return Optional.empty();
        String normalized = phone.trim();
        return players.values().stream()
                .filter(p -> normalized.equals(p.getPhone()))
                .findFirst();
    }

    @Override
    public Optional<Player> findByNickname(String nickname) {
        if (nickname == null) return Optional.empty();
        String normalized = nickname.trim();
        return players.values().stream()
                .filter(p -> normalized.equalsIgnoreCase(p.getNickname()))
                .findFirst();
    }

    @Override
    public long count() {
        return players.size();
    }

    @Override
    public boolean deleteById(Long id) {
        if (id == null) return false;
        return players.remove(id) != null;
    }

    @Override
    public void clear() {
        players.clear();
        nextId = 1;
    }
}
