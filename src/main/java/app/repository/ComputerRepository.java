package app.repository;

import app.domain.Computer;

import java.util.List;
import java.util.Optional;

public interface ComputerRepository {
    Computer save(Computer computer);
    Optional<Computer> findById(Long id);
    Optional<Computer> findByIdWithPlayer(Long id);
    Optional<Computer> findByIdForUpdate(Long id);
    List<Computer> findAll();
    List<Computer> findAllWithPlayer();
    List<Computer> findByOccupiedById(Long playerId);
    Optional<Computer> findByName(String name);
    Optional<Computer> findByIpAddress(String ipAddress);
    long count();
    boolean deleteById(Long id);
    void clear();
}
