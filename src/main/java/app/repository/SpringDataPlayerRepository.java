package app.repository;

import app.domain.Player;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SpringDataPlayerRepository extends JpaRepository<Player, Long> {

    Optional<Player> findByPhone(String phone);

    Optional<Player> findFirstByNicknameIgnoreCase(String nickname);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Player p WHERE p.id = :id")
    Optional<Player> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT DISTINCT p FROM Player p LEFT JOIN FETCH p.owner LEFT JOIN FETCH p.occupiedComputers WHERE p.id = :id")
    Optional<Player> findByIdWithDetails(@Param("id") Long id);

    @Query("SELECT DISTINCT p FROM Player p LEFT JOIN FETCH p.owner LEFT JOIN FETCH p.occupiedComputers ORDER BY p.id")
    List<Player> findAllWithComputers();

    @Query("SELECT DISTINCT p FROM Player p LEFT JOIN FETCH p.owner LEFT JOIN FETCH p.occupiedComputers WHERE p.owner.id = :ownerId ORDER BY p.id")
    List<Player> findAllByOwnerIdWithComputers(@Param("ownerId") Long ownerId);
}
