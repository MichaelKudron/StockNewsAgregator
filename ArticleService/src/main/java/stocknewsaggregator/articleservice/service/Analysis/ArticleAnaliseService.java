package stocknewsaggregator.articleservice.service.Analysis;

import stocknewsaggregator.articleservice.entity.Article;

import java.util.List;

public interface ArticleAnaliseService {
    void AnalyzeArticle();
    void AnalyzeArticles(List<Article> articles);
}
