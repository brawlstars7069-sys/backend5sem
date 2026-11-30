package app.repository;

import app.domain.Model.Player;

import java.util.List;
import java.util.Optional;

public interface PlayerRepository {
    Player save(Player player);
    Optional<Player> findById(Long id);
    List<Player> findAll();
    List<Player> findAllWithComputers();
    Optional<Player> findByPhone(String phone);
    Optional<Player> findByNickname(String nickname);
    boolean deleteById(Long id);
    void clear();
}
