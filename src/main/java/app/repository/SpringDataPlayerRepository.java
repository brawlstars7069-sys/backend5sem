package app.repository;

import app.domain.Player;
import app.domain.PlayerType;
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

    Optional<Player> findByNicknameNormalized(String nicknameNormalized);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Player p WHERE p.id = :id")
    Optional<Player> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT DISTINCT p FROM Player p LEFT JOIN FETCH p.owner LEFT JOIN FETCH p.occupiedComputers WHERE p.id = :id")
    Optional<Player> findByIdWithDetails(@Param("id") Long id);

    @Query("SELECT DISTINCT p FROM Player p LEFT JOIN FETCH p.owner LEFT JOIN FETCH p.occupiedComputers ORDER BY p.id")
    List<Player> findAllWithComputers();

    @Query("SELECT DISTINCT p FROM Player p LEFT JOIN FETCH p.owner LEFT JOIN FETCH p.occupiedComputers WHERE p.owner.id = :ownerId ORDER BY p.id")
    List<Player> findAllByOwnerIdWithComputers(@Param("ownerId") Long ownerId);

    @Query("""
            SELECT DISTINCT p FROM Player p
            LEFT JOIN FETCH p.owner
            LEFT JOIN FETCH p.occupiedComputers
            WHERE p.type IN :types
              AND (:activeFlag = 0
                   OR (:activeFlag = 1 AND p.occupiedComputers IS NOT EMPTY)
                   OR (:activeFlag = -1 AND p.occupiedComputers IS EMPTY))
              AND (:filterSearch = false
                   OR LOWER(p.nickname) LIKE :searchPattern ESCAPE '!'
                   OR LOWER(p.phone) LIKE :searchPattern ESCAPE '!')
            ORDER BY p.id
            """)
    List<Player> findFilteredWithComputers(
            @Param("types") List<PlayerType> types,
            @Param("activeFlag") int activeFlag,
            @Param("filterSearch") boolean filterSearch,
            @Param("searchPattern") String searchPattern
    );

    @Query("""
            SELECT DISTINCT p FROM Player p
            LEFT JOIN FETCH p.owner
            LEFT JOIN FETCH p.occupiedComputers
            WHERE p.owner.id = :ownerId
              AND p.type IN :types
              AND (:activeFlag = 0
                   OR (:activeFlag = 1 AND p.occupiedComputers IS NOT EMPTY)
                   OR (:activeFlag = -1 AND p.occupiedComputers IS EMPTY))
              AND (:filterSearch = false
                   OR LOWER(p.nickname) LIKE :searchPattern ESCAPE '!'
                   OR LOWER(p.phone) LIKE :searchPattern ESCAPE '!')
            ORDER BY p.id
            """)
    List<Player> findFilteredByOwnerIdWithComputers(
            @Param("ownerId") Long ownerId,
            @Param("types") List<PlayerType> types,
            @Param("activeFlag") int activeFlag,
            @Param("filterSearch") boolean filterSearch,
            @Param("searchPattern") String searchPattern
    );
}
