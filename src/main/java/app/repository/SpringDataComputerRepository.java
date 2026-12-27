package app.repository;

import app.domain.Computer;
import app.domain.ComputerStatus;
import app.domain.ComputerType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SpringDataComputerRepository extends JpaRepository<Computer, Long> {

    Optional<Computer> findByNameNormalized(String nameNormalized);

    Optional<Computer> findByIpAddress(String ipAddress);

    List<Computer> findByOccupiedById(Long playerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Computer c WHERE c.id = :id")
    Optional<Computer> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT c FROM Computer c LEFT JOIN FETCH c.occupiedBy p LEFT JOIN FETCH p.owner WHERE c.id = :id")
    Optional<Computer> findByIdWithPlayer(@Param("id") Long id);

    @Query("SELECT c FROM Computer c LEFT JOIN FETCH c.occupiedBy p LEFT JOIN FETCH p.owner ORDER BY c.id")
    List<Computer> findAllWithPlayer();

    @Query("""
            SELECT c FROM Computer c
            WHERE c.type IN :types
              AND c.status = :status
              AND (:filterMaxRate = false OR c.hourlyRate <= :maxRate)
            ORDER BY c.id
            """)
    List<Computer> findUnoccupiedFiltered(
            @Param("types") List<ComputerType> types,
            @Param("status") ComputerStatus status,
            @Param("filterMaxRate") boolean filterMaxRate,
            @Param("maxRate") double maxRate
    );

    @Query("""
            SELECT c FROM Computer c
            LEFT JOIN FETCH c.occupiedBy p
            LEFT JOIN FETCH p.owner
            WHERE c.type IN :types
              AND c.status IN :statuses
              AND (:filterMaxRate = false OR c.hourlyRate <= :maxRate)
            ORDER BY c.id
            """)
    List<Computer> findFilteredWithPlayer(
            @Param("types") List<ComputerType> types,
            @Param("statuses") List<ComputerStatus> statuses,
            @Param("filterMaxRate") boolean filterMaxRate,
            @Param("maxRate") double maxRate
    );
}
