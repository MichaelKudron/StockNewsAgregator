package stocknewsaggregator.authservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import stocknewsaggregator.authservice.entity.AppUser;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<AppUser, UUID> {
    Optional<AppUser> findByUsername(String username);
    boolean existsByUsername(String username);
}
