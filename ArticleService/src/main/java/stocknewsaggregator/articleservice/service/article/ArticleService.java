package stocknewsaggregator.articleservice.service.article;

import stocknewsaggregator.articleservice.dto.ArticleListItemDto;
import stocknewsaggregator.articleservice.dto.EntityDto.ArticleDto;
import stocknewsaggregator.articleservice.dto.CompanyArticleDto;
import stocknewsaggregator.articleservice.dto.LinkedCompanyDto;
import stocknewsaggregator.articleservice.dto.SentimentPointDto;
import stocknewsaggregator.articleservice.dto.SummaryDto;
import stocknewsaggregator.articleservice.dto.TrendingCompanyDto;

import java.util.List;
import java.util.UUID;

public interface ArticleService {
    List<CompanyArticleDto> GetArticlesByCompanyId(UUID companyId);
    SummaryDto GetSummary();
    List<ArticleListItemDto> GetLatest();
    List<ArticleListItemDto> GetLatestClassified();
    List<LinkedCompanyDto> GetArticleCompanies(UUID articleId);
    List<SentimentPointDto> GetSentimentTimeline(UUID companyId);
    List<ArticleListItemDto> GetNewsByDay(java.time.LocalDate date, UUID companyId);
    List<ArticleListItemDto> GetCompanyArticlesList(UUID companyId);
    List<TrendingCompanyDto> GetTrendingCompanies();

    ArticleDto GetArticleById(UUID id);

    /** Kasuje artykuł wraz z jego powiązaniami ze spółkami. */
    void DeleteArticle(UUID id);

    /** Zbiorcze statystyki (dziś, 7 dni, artykuły/dzień) — strona „Statystyki". */
    stocknewsaggregator.articleservice.dto.StatsDto GetStats();

    /** Stan pipeline'u przetwarzania — panel administracyjny. */
    stocknewsaggregator.articleservice.dto.PipelineStatusDto GetPipelineStatus();
}
