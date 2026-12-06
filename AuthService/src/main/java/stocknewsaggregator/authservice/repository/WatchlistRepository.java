package stocknewsaggregator.authservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import stocknewsaggregator.authservice.entity.WatchlistItem;

import java.util.List;
import java.util.UUID;

public interface WatchlistRepository extends JpaRepository<WatchlistItem, UUID> {
    List<WatchlistItem> findByUsernameOrderByCreatedAtDesc(String username);
    boolean existsByUsernameAndCompanyIsin(String username, String companyIsin);
    void deleteByUsernameAndCompanyIsin(String username, String companyIsin);
}
