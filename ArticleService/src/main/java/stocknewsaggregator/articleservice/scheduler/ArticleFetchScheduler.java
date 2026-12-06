package stocknewsaggregator.articleservice.scheduler;

import stocknewsaggregator.articleservice.service.download.ArticleDownloadService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import stocknewsaggregator.articleservice.service.matching.MatchingArticleCompanyService;
import stocknewsaggregator.articleservice.service.Analysis.ArticleAnaliseService;

@Service
@AllArgsConstructor
@Slf4j
public class ArticleFetchScheduler {
    ArticleDownloadService articleDownloadService;
    MatchingArticleCompanyService matchingArticleCompanyService;
    ArticleAnaliseService articleAnaliseService;
    @Scheduled(fixedRate = 1000 * 60 * 60, initialDelay = 0)
    public void fetchArticles() {
        articleDownloadService.fetchArticles(1);
        log.info("Pobrano artykuły");
        matchingArticleCompanyService.MatchArticleCompany();
        log.info("Powiązano spółki");
        articleAnaliseService.AnalyzeArticle();
        log.info("Przeanalizowano sentyment");
    }
}
