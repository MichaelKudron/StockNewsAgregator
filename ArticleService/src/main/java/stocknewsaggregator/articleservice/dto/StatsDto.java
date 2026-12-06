package stocknewsaggregator.articleservice.dto;

import java.time.LocalDate;
import java.util.List;

/** Zbiorcze statystyki dla strony „Statystyki". */
public record StatsDto(
        long articlesTotal,
        long articlesToday,
        long articlesLast7d,
        SentimentBreakdownDto sentimentToday,
        SentimentBreakdownDto sentimentLast7d,
        List<DayCountDto> articlesPerDay
) {
    public record SentimentBreakdownDto(long positive, long negative, long neutral, long mixed) {}
    public record DayCountDto(LocalDate day, long count) {}
}
