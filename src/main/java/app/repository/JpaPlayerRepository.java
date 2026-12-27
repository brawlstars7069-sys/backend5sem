package app.repository;

import app.domain.Player;
import app.domain.PlayerType;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public class JpaPlayerRepository implements PlayerRepository {

    private final SpringDataPlayerRepository jpaRepo;

    public JpaPlayerRepository(SpringDataPlayerRepository jpaRepo) {
        this.jpaRepo = jpaRepo;
    }

    @Override
    public Player save(Player player) {
        return jpaRepo.save(player);
    }

    @Override
    public Optional<Player> findById(Long id) {
        if (id == null) return Optional.empty();
        return jpaRepo.findById(id);
    }

    @Override
    public Optional<Player> findByIdWithDetails(Long id) {
        if (id == null) return Optional.empty();
        return jpaRepo.findByIdWithDetails(id);
    }

    @Override
    public Optional<Player> findByIdForUpdate(Long id) {
        if (id == null) return Optional.empty();
        return jpaRepo.findByIdForUpdate(id);
    }

    @Override
    public List<Player> findAll() {
        return jpaRepo.findAll();
    }

    @Override
    public List<Player> findAllWithComputers() {
        return jpaRepo.findAllWithComputers();
    }

    @Override
    public List<Player> findAllByOwnerIdWithComputers(Long ownerId) {
        if (ownerId == null) return List.of();
        return jpaRepo.findAllByOwnerIdWithComputers(ownerId);
    }

    @Override
    public List<Player> findFilteredWithComputers(PlayerType type, Boolean hasActiveComputers, String search) {
        List<PlayerType> types = type != null ? List.of(type) : List.of(PlayerType.values());
        int activeFlag = hasActiveComputers == null ? 0 : (hasActiveComputers ? 1 : -1);
        boolean filterSearch = search != null && !search.isBlank();
        String searchPattern = filterSearch ? "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%" : "%";
        return jpaRepo.findFilteredWithComputers(types, activeFlag, filterSearch, searchPattern);
    }

    @Override
    public List<Player> findFilteredByOwnerIdWithComputers(Long ownerId, PlayerType type, Boolean hasActiveComputers, String search) {
        if (ownerId == null) return List.of();
        List<PlayerType> types = type != null ? List.of(type) : List.of(PlayerType.values());
        int activeFlag = hasActiveComputers == null ? 0 : (hasActiveComputers ? 1 : -1);
        boolean filterSearch = search != null && !search.isBlank();
        String searchPattern = filterSearch ? "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%" : "%";
        return jpaRepo.findFilteredByOwnerIdWithComputers(ownerId, types, activeFlag, filterSearch, searchPattern);
    }

    private String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    @Override
    public Optional<Player> findByPhone(String phone) {
        if (phone == null) return Optional.empty();
        return jpaRepo.findByPhone(phone.trim());
    }

    @Override
    public Optional<Player> findByNickname(String nickname) {
        if (nickname == null) return Optional.empty();
        return jpaRepo.findByNicknameNormalized(nickname.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    public long count() {
        return jpaRepo.count();
    }

    @Override
    public boolean deleteById(Long id) {
        if (id == null || !jpaRepo.existsById(id)) return false;
        jpaRepo.deleteById(id);
        return true;
    }

    @Override
    public void clear() {
        jpaRepo.deleteAllInBatch();
    }
}
