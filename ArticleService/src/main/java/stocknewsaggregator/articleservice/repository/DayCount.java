package stocknewsaggregator.articleservice.repository;

import java.time.LocalDate;

/** Projekcja: dzień + liczba artykułów tego dnia. */
public interface DayCount {
    LocalDate getDay();
    long getCount();
}
