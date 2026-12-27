package app.repository;

import app.domain.Computer;
import app.domain.ComputerStatus;
import app.domain.ComputerType;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class FakeComputerRepository implements ComputerRepository {

    private final Map<Long, Computer> computers = new HashMap<>();
    private long nextId = 1;

    @Override
    public Computer save(Computer computer) {
        if (computer.getId() == null) {
            computer.setId(nextId++);
        }
        computers.put(computer.getId(), computer);
        return computer;
    }

    @Override
    public Optional<Computer> findById(Long id) {
        if (id == null) return Optional.empty();
        return Optional.ofNullable(computers.get(id));
    }

    @Override
    public Optional<Computer> findByIdWithPlayer(Long id) {
        return findById(id);
    }

    @Override
    public Optional<Computer> findByIdForUpdate(Long id) {
        return findById(id);
    }

    @Override
    public List<Computer> findAll() {
        return computers.values().stream()
                .sorted(Comparator.comparing(Computer::getId))
                .toList();
    }

    @Override
    public List<Computer> findAllWithPlayer() {
        return findAll();
    }

    @Override
    public List<Computer> findFiltered(ComputerType type, ComputerStatus status, Double maxRate) {
        return computers.values().stream()
                .filter(c -> type == null || c.getType() == type)
                .filter(c -> status == null || c.getStatus() == status)
                .filter(c -> maxRate == null || c.getHourlyRate() <= maxRate)
                .sorted(Comparator.comparing(Computer::getId))
                .toList();
    }

    @Override
    public List<Computer> findByOccupiedById(Long playerId) {
        if (playerId == null) return List.of();
        return computers.values().stream()
                .filter(c -> Objects.equals(c.getOccupiedByPlayerId(), playerId))
                .sorted(Comparator.comparing(Computer::getId))
                .toList();
    }

    @Override
    public Optional<Computer> findByName(String name) {
        if (name == null) return Optional.empty();
        String normalized = name.trim();
        return computers.values().stream()
                .filter(c -> normalized.equalsIgnoreCase(c.getName()))
                .findFirst();
    }

    @Override
    public Optional<Computer> findByIpAddress(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) return Optional.empty();
        String normalized = ipAddress.trim();
        return computers.values().stream()
                .filter(c -> normalized.equals(c.getIpAddress()))
                .findFirst();
    }

    @Override
    public long count() {
        return computers.size();
    }

    @Override
    public boolean deleteById(Long id) {
        if (id == null) return false;
        return computers.remove(id) != null;
    }

    @Override
    public void clear() {
        computers.clear();
        nextId = 1;
    }
}
