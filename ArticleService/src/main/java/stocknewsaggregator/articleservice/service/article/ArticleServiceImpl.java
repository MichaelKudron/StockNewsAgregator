package stocknewsaggregator.articleservice.service.article;


import stocknewsaggregator.articleservice.config.ServiceUrls;
import stocknewsaggregator.articleservice.dto.ArticleListItemDto;
import stocknewsaggregator.articleservice.dto.EntityDto.ArticleDto;
import stocknewsaggregator.articleservice.dto.CompanyArticleDto;
import stocknewsaggregator.articleservice.dto.LinkedCompanyDto;
import stocknewsaggregator.articleservice.dto.MatchingCompanyDto;
import stocknewsaggregator.articleservice.dto.SentimentPointDto;
import stocknewsaggregator.articleservice.dto.SummaryDto;
import stocknewsaggregator.articleservice.dto.TrendingCompanyDto;
import stocknewsaggregator.articleservice.repository.SentimentDayCount;
import stocknewsaggregator.articleservice.entity.Article;
import stocknewsaggregator.articleservice.entity.ArticleCompanyLink;
import stocknewsaggregator.articleservice.entity.enums.Sentiment;
import stocknewsaggregator.articleservice.mapper.ArticleMapper;
import stocknewsaggregator.articleservice.repository.ArticleCompanyLinkRepository;
import stocknewsaggregator.articleservice.repository.ArticleRepository;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Slf4j
public class ArticleServiceImpl implements ArticleService {
    private final ArticleRepository articleRepository;
    private final ArticleCompanyLinkRepository articleCompanyLinkRepository;
    private final WebClient webClient;
    private final ServiceUrls serviceUrls;

    @Override
    public List<CompanyArticleDto> GetArticlesByCompanyId(UUID companyId) {
        List<ArticleCompanyLink> links = articleCompanyLinkRepository.findByCompanyId(companyId);
        if (links.isEmpty()) return List.of();

        // pobierz artykuły hurtowo (bez N+1)
        Map<UUID, Article> articleById = articleRepository.findAllById(
                        links.stream().map(ArticleCompanyLink::getArticleId).distinct().toList())
                .stream().collect(Collectors.toMap(Article::getId, a -> a, (a, b) -> a));

        java.util.Set<UUID> seenArticles = new java.util.HashSet<>();
        return links.stream()
                .filter(l -> articleById.containsKey(l.getArticleId()))
                // najnowsze pierwsze (żeby „5 ostatnich" było faktycznie najświeższe)
                .sorted(Comparator.comparing(
                        (ArticleCompanyLink l) -> articleById.get(l.getArticleId()).getPublishedAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                // dedup — jeden wiersz na artykuł (gdyby był podwójny link)
                .filter(l -> seenArticles.add(l.getArticleId()))
                .map(l -> {
                    Article article = articleById.get(l.getArticleId());
                    CompanyArticleDto dto = new CompanyArticleDto();
                    dto.setArticleId(article.getId());
                    dto.setArticleTitle(article.getTitle());
                    dto.setSentiment(l.getSentiment() != null
                            ? l.getSentiment().name().toLowerCase() : "neutral");
                    dto.setRationale(l.getRationale());
                    dto.setMatchLevel(l.getMatchLevel());
                    return dto;
                })
                .toList();
    }

    @Override
    public SummaryDto GetSummary() {
        List<ArticleCompanyLink> links =
                articleCompanyLinkRepository.findByCreatedAtAfter(LocalDateTime.now().minusDays(7));
        SummaryDto summary = new SummaryDto();
        summary.setPositive(links.stream().filter(l -> l.getSentiment() == Sentiment.POSITIVE).count());
        summary.setNegative(links.stream().filter(l -> l.getSentiment() == Sentiment.NEGATIVE).count());
        summary.setNeutral(links.stream().filter(l -> l.getSentiment() == Sentiment.NEUTRAL).count());
        return summary;
    }

    @Override
    public List<ArticleListItemDto> GetLatest() {
        return toListItems(articleRepository.findLatest(PageRequest.of(0, 100)));
    }

    @Override
    public List<ArticleListItemDto> GetLatestClassified() {
        // Bierzemy więcej najnowszych PRZEanalizowanych, bo po odfiltrowaniu
        // do jednoznacznie pozytywnych/negatywnych (bez MIXED/NEUTRAL) zostaje mniej.
        return toListItems(articleRepository.findLatestAnalyzed(PageRequest.of(0, 40))).stream()
                .filter(dto -> "positive".equals(dto.getSentiment())
                        || "negative".equals(dto.getSentiment()))
                .limit(12)
                .toList();
    }

    @Override
    public List<LinkedCompanyDto> GetArticleCompanies(UUID articleId) {
        List<ArticleCompanyLink> links = articleCompanyLinkRepository.findByArticleId(articleId);
        Map<UUID, LinkedCompanyDto> companyById = resolveCompanies(
                links.stream().map(ArticleCompanyLink::getCompanyId).collect(Collectors.toSet()));
        return links.stream()
                .map(l -> companyById.get(l.getCompanyId()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    @Override
    public List<TrendingCompanyDto> GetTrendingCompanies() {
        return articleCompanyLinkRepository
                .findTopCompaniesSince(LocalDateTime.now().minusDays(2), PageRequest.of(0, 5))
                .stream()
                .map(count -> {
                    MatchingCompanyDto company = webClient.get()
                            .uri(serviceUrls.getCompany() + "/api/v1/company/matching/" + count.getCompanyId())
                            .retrieve()
                            .bodyToMono(MatchingCompanyDto.class)
                            .retryWhen(Retry.backoff(3, Duration.ofSeconds(2))
                                    .filter(WebClientRequestException.class::isInstance))
                            .block();
                    return new TrendingCompanyDto(
                            company.getName(), company.getTicker(), company.getIsin(), count.getCount());
                })
                .toList();
    }

    @Override
    public List<SentimentPointDto> GetSentimentTimeline(UUID companyId) {
        List<SentimentDayCount> daily = companyId == null
                ? articleCompanyLinkRepository.sentimentTimeline()
                : articleCompanyLinkRepository.sentimentTimelineByCompany(companyId);

        List<SentimentPointDto> points = new ArrayList<>();
        long cumulative = 0;
        for (SentimentDayCount d : daily) {
            cumulative += d.getNet();
            points.add(new SentimentPointDto(d.getDay(), cumulative, d.getNet()));
        }
        return points;
    }

    @Override
    public List<ArticleListItemDto> GetNewsByDay(java.time.LocalDate date, UUID companyId) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        List<Article> articles = companyId == null
                ? articleRepository.findPublishedBetween(start, end)
                : articleRepository.findByCompanyPublishedBetween(companyId, start, end);
        // tylko newsy, które faktycznie ruszyły sentyment (pozytywny/negatywny) —
        // pomijamy ogólne wiadomości bez sentymentu / neutralne / mieszane (netto 0).
        return toListItems(articles).stream()
                .filter(dto -> "positive".equals(dto.getSentiment())
                        || "negative".equals(dto.getSentiment()))
                .toList();
    }

    @Override
    public List<ArticleListItemDto> GetCompanyArticlesList(UUID companyId) {
        return toListItems(articleRepository.findByCompany(companyId));
    }

    @Override
    public ArticleDto GetArticleById(UUID id) {
        return ArticleMapper.toDto(articleRepository.findById(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Nie znaleziono artykułu")));
    }

    @Override
    public stocknewsaggregator.articleservice.dto.StatsDto GetStats() {
        java.time.LocalDate today = java.time.LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
        LocalDateTime weekStart = today.minusDays(6).atStartOfDay();
        LocalDateTime perDayStart = today.minusDays(13).atStartOfDay(); // ostatnie 14 dni

        long total = articleRepository.count();
        long articlesToday = articleRepository.countPublishedBetween(todayStart, tomorrowStart);
        long articlesLast7d = articleRepository.countPublishedBetween(weekStart, tomorrowStart);

        var sentToday = toBreakdown(articleCompanyLinkRepository.sentimentBreakdown(todayStart, tomorrowStart));
        var sent7d = toBreakdown(articleCompanyLinkRepository.sentimentBreakdown(weekStart, tomorrowStart));

        List<stocknewsaggregator.articleservice.dto.StatsDto.DayCountDto> perDay =
                articleRepository.articlesPerDay(perDayStart).stream()
                        .map(d -> new stocknewsaggregator.articleservice.dto.StatsDto.DayCountDto(d.getDay(), d.getCount()))
                        .toList();

        return new stocknewsaggregator.articleservice.dto.StatsDto(
                total, articlesToday, articlesLast7d, sentToday, sent7d, perDay);
    }

    private stocknewsaggregator.articleservice.dto.StatsDto.SentimentBreakdownDto toBreakdown(
            List<stocknewsaggregator.articleservice.repository.SentimentCount> counts) {
        long pos = 0, neg = 0, neu = 0, mix = 0;
        for (var c : counts) {
            switch (c.getSentiment()) {
                case "POSITIVE" -> pos = c.getCount();
                case "NEGATIVE" -> neg = c.getCount();
                case "NEUTRAL" -> neu = c.getCount();
                case "MIXED" -> mix = c.getCount();
                default -> { }
            }
        }
        return new stocknewsaggregator.articleservice.dto.StatsDto.SentimentBreakdownDto(pos, neg, neu, mix);
    }

    @Override
    public stocknewsaggregator.articleservice.dto.PipelineStatusDto GetPipelineStatus() {
        return new stocknewsaggregator.articleservice.dto.PipelineStatusDto(
                articleRepository.countByProcessingStatus(stocknewsaggregator.articleservice.entity.enums.ProcessingStatus.FETCHED),
                articleRepository.countByProcessingStatus(stocknewsaggregator.articleservice.entity.enums.ProcessingStatus.MATCHED),
                articleRepository.countByProcessingStatus(stocknewsaggregator.articleservice.entity.enums.ProcessingStatus.UNMATCHED),
                articleRepository.countByProcessingStatus(stocknewsaggregator.articleservice.entity.enums.ProcessingStatus.PROCESSED),
                articleRepository.count(),
                articleRepository.findLastFetchedAt(),
                articleCompanyLinkRepository.count(),
                articleCompanyLinkRepository.countWithRationale()
        );
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public void DeleteArticle(UUID id) {
        // Najpierw powiązania ze spółkami, potem sam artykuł — w jednej transakcji.
        articleCompanyLinkRepository.deleteByArticleId(id);
        articleRepository.deleteById(id);
    }

    // ── Pomocnicze ────────────────────────────────────────────────────────────

    /**
     * Buduje elementy listy dla podanych artykułów: dokleja przeważający sentyment
     * i powiązane spółki. Linki i spółki pobierane hurtowo (bez N+1).
     */
    private List<ArticleListItemDto> toListItems(List<Article> articles) {
        if (articles.isEmpty()) {
            return List.of();
        }
        List<UUID> articleIds = articles.stream().map(Article::getId).toList();
        List<ArticleCompanyLink> links = articleCompanyLinkRepository.findByArticleIdIn(articleIds);

        Map<UUID, List<ArticleCompanyLink>> linksByArticle = links.stream()
                .collect(Collectors.groupingBy(ArticleCompanyLink::getArticleId));
        Map<UUID, LinkedCompanyDto> companyById = resolveCompanies(
                links.stream().map(ArticleCompanyLink::getCompanyId).collect(Collectors.toSet()));

        return articles.stream().map(a -> {
            List<ArticleCompanyLink> aLinks = linksByArticle.getOrDefault(a.getId(), List.of());
            List<LinkedCompanyDto> companies = aLinks.stream()
                    .map(l -> companyById.get(l.getCompanyId()))
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            return new ArticleListItemDto(
                    a.getId(),
                    a.getTitle(),
                    a.getSourceCode(),
                    a.getSummary(),
                    a.getPublishedAt(),
                    dominantSentiment(aLinks),
                    companies);
        }).toList();
    }

    /**
     * Hurtowo rozwiązuje id spółek → lekki DTO (jedno zapytanie do CompanyService).
     * Fail-soft: wzbogacenie o spółki jest opcjonalne — jeśli CompanyService nie
     * odpowie (np. brak endpointu / niedostępny), zwracamy pustą mapę zamiast
     * wywalać całą listę newsów.
     */
    private Map<UUID, LinkedCompanyDto> resolveCompanies(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        try {
            List<MatchingCompanyDto> resolved = webClient.post()
                    .uri(serviceUrls.getCompany() + "/api/v1/company/matching/batch")
                    .bodyValue(ids)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<List<MatchingCompanyDto>>() {})
                    .retryWhen(Retry.backoff(3, Duration.ofSeconds(2))
                            .filter(WebClientRequestException.class::isInstance))
                    .block();
            if (resolved == null) {
                return Map.of();
            }
            Map<UUID, LinkedCompanyDto> map = new HashMap<>();
            for (MatchingCompanyDto c : resolved) {
                map.put(c.getId(), new LinkedCompanyDto(c.getIsin(), c.getTicker(), c.getName()));
            }
            return map;
        } catch (Exception e) {
            log.warn("resolveCompanies nie powiodło się, zwracam brak spółek: {}", e.getMessage());
            return Map.of();
        }
    }

    /** Przeważający sentyment artykułu = z powiązania o najwyższym matchScore. */
    private String dominantSentiment(List<ArticleCompanyLink> links) {
        return links.stream()
                .filter(l -> l.getSentiment() != null)
                .max(Comparator.comparingDouble(ArticleCompanyLink::getMatchScore))
                .map(l -> l.getSentiment().name().toLowerCase())
                .orElse(null);
    }
}
