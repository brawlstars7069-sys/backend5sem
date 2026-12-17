package app.repository;

import app.domain.Player;

import java.util.List;
import java.util.Optional;

public interface PlayerRepository {
    Player save(Player player);
    Optional<Player> findById(Long id);
    Optional<Player> findByIdWithDetails(Long id);
    Optional<Player> findByIdForUpdate(Long id);
    List<Player> findAll();
    List<Player> findAllWithComputers();
    List<Player> findAllByOwnerIdWithComputers(Long ownerId);
    Optional<Player> findByPhone(String phone);
    Optional<Player> findByNickname(String nickname);
    long count();
    boolean deleteById(Long id);
    void clear();
}
