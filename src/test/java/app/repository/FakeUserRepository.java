package app.repository;

import app.domain.UserAccount;
import app.domain.UserRole;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public class FakeUserRepository implements UserRepository {

    private final Map<Long, UserAccount> users = new HashMap<>();
    private long nextId = 1;

    @Override
    public UserAccount save(UserAccount user) {
        if (user.getId() == null) {
            user.setId(nextId++);
        }
        users.put(user.getId(), user);
        return user;
    }

    @Override
    public Optional<UserAccount> findById(Long id) {
        if (id == null) return Optional.empty();
        return Optional.ofNullable(users.get(id));
    }

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        if (username == null) return Optional.empty();
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        return users.values().stream()
                .filter(u -> normalized.equals(u.getUsername()))
                .findFirst();
    }

    @Override
    public List<UserAccount> findAll() {
        return users.values().stream()
                .sorted(Comparator.comparing(UserAccount::getId))
                .toList();
    }

    @Override
    public List<UserAccount> findAllAdminsForUpdate() {
        return users.values().stream()
                .filter(u -> u.getRole() == UserRole.ADMIN)
                .sorted(Comparator.comparing(UserAccount::getId))
                .toList();
    }

    @Override
    public long count() {
        return users.size();
    }

    @Override
    public boolean deleteById(Long id) {
        if (id == null) return false;
        return users.remove(id) != null;
    }

    @Override
    public void clear() {
        users.clear();
        nextId = 1;
    }
}
