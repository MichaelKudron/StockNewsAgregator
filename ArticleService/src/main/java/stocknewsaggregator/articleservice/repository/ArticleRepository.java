package stocknewsaggregator.articleservice.repository;

import stocknewsaggregator.articleservice.entity.Article;
import stocknewsaggregator.articleservice.entity.enums.ProcessingStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ArticleRepository extends JpaRepository<Article, UUID> {
    boolean existsByUrl(String url);
    List<Article> findByProcessingStatus(ProcessingStatus processingStatus);

    @Query("select a from Article a order by a.publishedAt desc nulls last")
    List<Article> findLatest(Pageable pageable);

    // Najnowsze artykuły, które mają już policzony sentyment (choć jedno powiązanie).
    @Query("select distinct a from Article a " +
            "join ArticleCompanyLink l on l.articleId = a.id " +
            "where l.sentiment is not null " +
            "order by a.publishedAt desc nulls last")
    List<Article> findLatestAnalyzed(Pageable pageable);

    // Artykuły opublikowane w danym dniu (zakres [start, end)) — cały rynek.
    @Query("select a from Article a " +
            "where a.publishedAt >= :start and a.publishedAt < :end " +
            "order by a.publishedAt desc")
    List<Article> findPublishedBetween(LocalDateTime start, LocalDateTime end);

    // Jak wyżej, ale tylko powiązane z daną spółką.
    @Query("select distinct a from Article a " +
            "join ArticleCompanyLink l on l.articleId = a.id " +
            "where l.companyId = :companyId and a.publishedAt >= :start and a.publishedAt < :end " +
            "order by a.publishedAt desc")
    List<Article> findByCompanyPublishedBetween(UUID companyId, LocalDateTime start, LocalDateTime end);

    // Wszystkie artykuły powiązane z daną spółką (najnowsze pierwsze) — podstrona newsów spółki.
    @Query("select distinct a from Article a " +
            "join ArticleCompanyLink l on l.articleId = a.id " +
            "where l.companyId = :companyId " +
            "order by a.publishedAt desc nulls last")
    List<Article> findByCompany(UUID companyId);

    // Artykuły opublikowane w danym dniu, które MAJĄ już powiązania — do re-processingu.
    @Query("select distinct a from Article a " +
            "join ArticleCompanyLink l on l.articleId = a.id " +
            "where a.publishedAt >= :start and a.publishedAt < :end")
    List<Article> findLinkedPublishedBetween(LocalDateTime start, LocalDateTime end);

    // Artykuły, którym choć jedno powiązanie nie ma jeszcze uzasadnienia — backfill rationale.
    @Query("select distinct a from Article a " +
            "join ArticleCompanyLink l on l.articleId = a.id " +
            "where l.rationale is null or l.rationale = '' " +
            "order by a.publishedAt desc nulls last")
    List<Article> findWithMissingRationale();

    // ── Statystyki / stan pipeline'u ──────────────────────────────────────────
    long countByProcessingStatus(ProcessingStatus status);

    @Query("select max(a.fetchedAt) from Article a")
    LocalDateTime findLastFetchedAt();

    @Query("select count(a) from Article a where a.publishedAt >= :start and a.publishedAt < :end")
    long countPublishedBetween(LocalDateTime start, LocalDateTime end);

    // Liczba artykułów na dzień publikacji od :start (do wykresu słupkowego).
    @Query(value = """
        select cast(published_at as date) as day, count(*) as count
        from article
        where published_at is not null and published_at >= :start
        group by cast(published_at as date)
        order by day
    """, nativeQuery = true)
    List<DayCount> articlesPerDay(LocalDateTime start);
}
