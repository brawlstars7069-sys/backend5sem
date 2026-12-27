package app.repository;

import app.domain.UserAccount;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Repository
public class JpaUserRepository implements UserRepository {

    private final SpringDataUserRepository jpaRepo;

    public JpaUserRepository(SpringDataUserRepository jpaRepo) {
        this.jpaRepo = jpaRepo;
    }

    @Override
    public UserAccount save(UserAccount user) {
        return jpaRepo.save(user);
    }

    @Override
    public Optional<UserAccount> findById(Long id) {
        if (id == null) return Optional.empty();
        return jpaRepo.findById(id);
    }

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        if (username == null) return Optional.empty();
        return jpaRepo.findByUsername(username.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    public List<UserAccount> findAll() {
        return jpaRepo.findAllByOrderByIdAsc();
    }

    @Override
    public List<UserAccount> findAllAdminsForUpdate() {
        return jpaRepo.findAllAdminsForUpdate();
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
