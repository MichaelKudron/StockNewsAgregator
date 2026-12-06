package stocknewsaggregator.articleservice.dto;

import java.time.LocalDateTime;

/** Stan pipeline'u przetwarzania — panel administracyjny. */
public record PipelineStatusDto(
        long fetched,
        long matched,
        long unmatched,
        long processed,
        long articlesTotal,
        LocalDateTime lastFetchedAt,
        long linksTotal,
        long linksWithRationale
) {}
