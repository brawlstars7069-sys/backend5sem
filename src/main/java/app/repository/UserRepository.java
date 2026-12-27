package app.repository;

import app.domain.UserAccount;

import java.util.List;
import java.util.Optional;

public interface UserRepository {
    UserAccount save(UserAccount user);
    Optional<UserAccount> findById(Long id);
    Optional<UserAccount> findByUsername(String username);
    List<UserAccount> findAll();
    List<UserAccount> findAllAdminsForUpdate();
    long count();
    boolean deleteById(Long id);
    void clear();
}
