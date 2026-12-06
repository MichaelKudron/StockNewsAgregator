package stocknewsaggregator.articleservice.service.reprocess;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import stocknewsaggregator.articleservice.dto.ReprocessResultDto;
import stocknewsaggregator.articleservice.entity.Article;
import stocknewsaggregator.articleservice.entity.enums.ProcessingStatus;
import stocknewsaggregator.articleservice.repository.ArticleCompanyLinkRepository;
import stocknewsaggregator.articleservice.repository.ArticleRepository;
import stocknewsaggregator.articleservice.service.Analysis.ArticleAnaliseService;
import stocknewsaggregator.articleservice.service.matching.MatchingArticleCompanyService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Ponowne przetworzenie (nowe wiązanie + analiza) artykułów z danego dnia,
 * KTÓRE MAJĄ już powiązania. Artykuły bez powiązań są pomijane.
 * Ciężka praca (LLM) leci w tle — endpoint wraca od razu.
 */
@Service
@AllArgsConstructor
@Slf4j
public class ReprocessService {
    private final ArticleRepository articleRepository;
    private final ArticleCompanyLinkRepository articleCompanyLinkRepository;
    private final MatchingArticleCompanyService matchingService;
    private final ArticleAnaliseService analyseService;
    private final PlatformTransactionManager txManager;

    // jeden wątek — nie chcemy nakładających się przebiegów
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    /** Ile artykułów czeka na uzupełnienie uzasadnień (bez uruchamiania przebiegu). */
    public int countPendingRationale() {
        return articleRepository.findWithMissingRationale().size();
    }

    /** Bezpieczny backfill: re-analiza sentymentu (Bielik) dla artykułów, którym brakuje
     * rationale. NIE kasuje linków i NIE re-matchuje — tylko uzupełnia uzasadnienia. */
    public ReprocessResultDto backfillMissingRationale() {
        List<UUID> ids = articleRepository.findWithMissingRationale()
                .stream().map(Article::getId).toList();

        if (ids.isEmpty()) {
            return new ReprocessResultDto(0, "nothing");
        }

        EXECUTOR.submit(() -> runReanalysis(ids));
        return new ReprocessResultDto(ids.size(), "started");
    }

    /** W tle: tylko re-analiza sentymentu (uzupełnia rationale na istniejących linkach). */
    private void runReanalysis(List<UUID> ids) {
        try {
            analyseService.AnalyzeArticles(articleRepository.findAllById(ids));
            log.info("Backfill zakończony dla {} artykułów", ids.size());
        } catch (Exception e) {
            log.warn("Backfill nie powiódł się: {}", e.getMessage());
        }
    }

    /** Pełny re-processing ostatnich N dni: nowe wiązanie (Bielik) + analiza. Destrukcyjny
     * (kasuje linki). Zostawiony na potem — JAZDA używa bezpiecznego backfillu. */
    public ReprocessResultDto reprocessLastDays(int days) {
        int span = Math.max(1, days);
        LocalDateTime start = LocalDate.now().minusDays(span - 1L).atStartOfDay();
        LocalDateTime end = LocalDate.now().plusDays(1).atStartOfDay();

        List<UUID> ids = articleRepository.findLinkedPublishedBetween(start, end)
                .stream().map(Article::getId).toList();

        if (ids.isEmpty()) {
            return new ReprocessResultDto(0, "nothing");
        }

        EXECUTOR.submit(() -> runReprocess(ids));
        return new ReprocessResultDto(ids.size(), "started");
    }

    /** W tle: kasuje stare linki → nowe wiązanie Bielikiem → analiza sentymentu.
     * Wątek tła nie ma auto-transakcji — kasowanie/reset owijamy programowo. */
    private void runReprocess(List<UUID> ids) {
        try {
            TransactionTemplate tx = new TransactionTemplate(txManager);
            tx.executeWithoutResult(status -> {
                articleCompanyLinkRepository.deleteByArticleIdIn(ids);
                List<Article> articles = articleRepository.findAllById(ids);
                for (Article article : articles) {
                    article.setProcessingStatus(ProcessingStatus.FETCHED);
                }
                articleRepository.saveAll(articles);
            });

            matchingService.MatchArticles(articleRepository.findAllById(ids));

            List<Article> matched = articleRepository.findAllById(ids).stream()
                    .filter(a -> a.getProcessingStatus() == ProcessingStatus.MATCHED)
                    .toList();
            analyseService.AnalyzeArticles(matched);

            log.info("Ponowne przetwarzanie zakończone dla {} artykułów", ids.size());
        } catch (Exception e) {
            log.warn("Ponowne przetwarzanie nie powiodło się: {}", e.getMessage());
        }
    }
}
