package stocknewsaggregator.authservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import stocknewsaggregator.authservice.entity.ArticleComment;

import java.util.List;
import java.util.UUID;

public interface CommentRepository extends JpaRepository<ArticleComment, UUID> {
    List<ArticleComment> findByArticleIdOrderByCreatedAtDesc(UUID articleId);
    long countByArticleId(UUID articleId);
}
