package stocknewsaggregator.articleservice.service.matching;

import stocknewsaggregator.articleservice.entity.Article;

import java.util.List;

public interface MatchingArticleCompanyService {
    void MatchArticleCompany();
    void MatchArticles(List<Article> articles);
}
