package app.repository;

import app.domain.Computer;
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

    Optional<Computer> findFirstByNameIgnoreCase(String name);

    Optional<Computer> findByIpAddress(String ipAddress);

    List<Computer> findByOccupiedById(Long playerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Computer c WHERE c.id = :id")
    Optional<Computer> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT c FROM Computer c LEFT JOIN FETCH c.occupiedBy p LEFT JOIN FETCH p.owner WHERE c.id = :id")
    Optional<Computer> findByIdWithPlayer(@Param("id") Long id);

    @Query("SELECT c FROM Computer c LEFT JOIN FETCH c.occupiedBy p LEFT JOIN FETCH p.owner ORDER BY c.id")
    List<Computer> findAllWithPlayer();
}
