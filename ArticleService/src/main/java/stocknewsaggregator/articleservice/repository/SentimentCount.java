package stocknewsaggregator.articleservice.repository;

/** Projekcja: etykieta sentymentu + liczba powiązań. */
public interface SentimentCount {
    String getSentiment();
    long getCount();
}
