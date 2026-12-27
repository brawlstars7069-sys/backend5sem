package app.repository;

import app.domain.Computer;
import app.domain.ComputerStatus;
import app.domain.ComputerType;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public class JpaComputerRepository implements ComputerRepository {

    private final SpringDataComputerRepository jpaRepo;

    public JpaComputerRepository(SpringDataComputerRepository jpaRepo) {
        this.jpaRepo = jpaRepo;
    }

    @Override
    public Computer save(Computer computer) {
        return jpaRepo.save(computer);
    }

    @Override
    public Optional<Computer> findById(Long id) {
        if (id == null) return Optional.empty();
        return jpaRepo.findById(id);
    }

    @Override
    public Optional<Computer> findByIdWithPlayer(Long id) {
        if (id == null) return Optional.empty();
        return jpaRepo.findByIdWithPlayer(id);
    }

    @Override
    public Optional<Computer> findByIdForUpdate(Long id) {
        if (id == null) return Optional.empty();
        return jpaRepo.findByIdForUpdate(id);
    }

    @Override
    public List<Computer> findAll() {
        return jpaRepo.findAll();
    }

    @Override
    public List<Computer> findAllWithPlayer() {
        return jpaRepo.findAllWithPlayer();
    }

    @Override
    public List<Computer> findFiltered(ComputerType type, ComputerStatus status, Double maxRate) {
        List<ComputerType> types = type != null ? List.of(type) : List.of(ComputerType.values());
        boolean filterMaxRate = maxRate != null;
        double effectiveMaxRate = filterMaxRate ? maxRate : 0.0;

        if (status == ComputerStatus.AVAILABLE || status == ComputerStatus.MAINTENANCE) {
            return jpaRepo.findUnoccupiedFiltered(types, status, filterMaxRate, effectiveMaxRate);
        }

        List<ComputerStatus> statuses = status != null ? List.of(status) : List.of(ComputerStatus.values());
        return jpaRepo.findFilteredWithPlayer(types, statuses, filterMaxRate, effectiveMaxRate);
    }

    @Override
    public List<Computer> findByOccupiedById(Long playerId) {
        if (playerId == null) return List.of();
        return jpaRepo.findByOccupiedById(playerId);
    }

    @Override
    public Optional<Computer> findByName(String name) {
        if (name == null) return Optional.empty();
        return jpaRepo.findByNameNormalized(name.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    public Optional<Computer> findByIpAddress(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) return Optional.empty();
        return jpaRepo.findByIpAddress(ipAddress.trim());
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
