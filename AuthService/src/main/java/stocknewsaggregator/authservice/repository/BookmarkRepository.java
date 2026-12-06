package stocknewsaggregator.authservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import stocknewsaggregator.authservice.entity.Bookmark;

import java.util.List;
import java.util.UUID;

public interface BookmarkRepository extends JpaRepository<Bookmark, UUID> {
    List<Bookmark> findByUsernameOrderByCreatedAtDesc(String username);
    boolean existsByUsernameAndArticleId(String username, UUID articleId);
    void deleteByUsernameAndArticleId(String username, UUID articleId);
}
