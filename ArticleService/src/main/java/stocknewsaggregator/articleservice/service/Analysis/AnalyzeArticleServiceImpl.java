package stocknewsaggregator.articleservice.service.Analysis;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.util.retry.Retry;
import stocknewsaggregator.articleservice.config.ServiceUrls;
import stocknewsaggregator.articleservice.dto.*;
import stocknewsaggregator.articleservice.dto.EntityDto.CompanySentimentResponseDto;
import stocknewsaggregator.articleservice.entity.Article;
import stocknewsaggregator.articleservice.entity.ArticleCompanyLink;
import stocknewsaggregator.articleservice.entity.enums.ProcessingStatus;
import stocknewsaggregator.articleservice.entity.enums.Sentiment;
import stocknewsaggregator.articleservice.repository.ArticleCompanyLinkRepository;
import stocknewsaggregator.articleservice.repository.ArticleRepository;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
@Service
@AllArgsConstructor
@Slf4j

public class AnalyzeArticleServiceImpl implements ArticleAnaliseService{
    private final ArticleRepository articleRepository;
    private final ArticleCompanyLinkRepository articleCompanyLinkRepository;
    private final WebClient webClient;
    private final ServiceUrls serviceUrls;
    @Override
    public void AnalyzeArticle() {
        AnalyzeArticles(articleRepository.findByProcessingStatus(ProcessingStatus.MATCHED));
    }

    @Override
    public void AnalyzeArticles(List<Article> articles) {
        // każdy artykuł osobno — wolny/padnięty LLM na jednym nie przerywa reszty
        for (Article article : articles) {
            try {
                analyzeOneArticle(article);
            } catch (Exception e) {
                log.warn("Analiza nie powiodła się dla artykułu {}: {}", article.getId(), e.getMessage());
            }
        }
    }

    private void analyzeOneArticle(Article article) {
        List<ArticleCompanyLink> links = articleCompanyLinkRepository.findByArticleId(article.getId());
        if (links.isEmpty()) return;

        // Grupujemy po spółce: jedna analiza na spółkę, wynik na wszystkie jej linki.
        // Przetwarzamy i ZAPISUJEMY spółka po spółce — płynny postęp + odporność
        // (awaria/wolny LLM na jednej spółce nie przerywa reszty artykułu).
        Map<UUID, List<ArticleCompanyLink>> byCompany = links.stream()
                .collect(Collectors.groupingBy(ArticleCompanyLink::getCompanyId));

        for (Map.Entry<UUID, List<ArticleCompanyLink>> entry : byCompany.entrySet()) {
            try {
                MatchingCompanyDto company = webClient.get()
                        .uri(serviceUrls.getCompany() + "/api/v1/company/matching/" + entry.getKey())
                        .retrieve()
                        .bodyToMono(MatchingCompanyDto.class)
                        .retryWhen(Retry.backoff(3, Duration.ofSeconds(2))
                                .filter(WebClientRequestException.class::isInstance))
                        .block();

                List<ArticleCompanyLink> companyLinks = entry.getValue();
                SentimentCompanyDto companyDto = new SentimentCompanyDto();
                companyDto.setCompanyId(company.getId());
                companyDto.setName(company.getName());
                companyDto.setTicker(company.getTicker());
                String phrase = companyLinks.get(0).getMatchedPhrase() == null
                        ? company.getName() : companyLinks.get(0).getMatchedPhrase();
                companyDto.setEvidence(getTextToAnalyze(article, phrase));

                CompanySentimentRequestDto request = new CompanySentimentRequestDto();
                request.setArticleId(article.getId());
                request.setTitle(article.getTitle());
                request.setSummary(article.getSummary());
                request.setContent(article.getContent());
                request.setCompanies(List.of(companyDto));

                CompanySentimentResponseDto response = webClient.post()
                        .uri(serviceUrls.getAnalysis() + "/api/v1/company-sentiment")
                        .bodyValue(request)
                        .retrieve()
                        .bodyToMono(CompanySentimentResponseDto.class)
                        .retryWhen(Retry.backoff(3, Duration.ofSeconds(2))
                                .filter(WebClientRequestException.class::isInstance))
                        .block();

                if (response != null && !response.getResults().isEmpty()) {
                    SentimentResultDto result = response.getResults().get(0);
                    for (ArticleCompanyLink link : companyLinks) {
                        link.setSentiment(result.getSentiment());
                        link.setRationale(result.getReason());
                    }
                    articleCompanyLinkRepository.saveAll(companyLinks); // zapis przyrostowy
                }
            } catch (Exception e) {
                log.warn("Sentyment nie powiódł się dla spółki {} w artykule {}: {}",
                        entry.getKey(), article.getId(), e.getMessage());
            }
        }

        article.setProcessingStatus(ProcessingStatus.PROCESSED);
        articleRepository.save(article);
    }


    private List<String> cutToPhrases(String content){
        return new ArrayList<String>(Arrays.asList(content.split("(?<=[.!?])\\s+")));
    }
    private int findPhrase(List<String> phrases, String phrase){
        if(phrases.isEmpty()) return -1;
        int highestLength = 0;
        int highestIndex = 0;
        for(String p : phrases){
            if(p.toLowerCase().contains(phrase.toLowerCase()) && p.length() > highestLength) {
                highestIndex = phrases.indexOf(p);
                highestLength = p.length();

            }



        }
        if(highestLength == 0){
            return -1;
        }
        else return highestIndex;
    }
    private List<String> getTextToAnalyze(Article article ,String phrase){
        String textToAnalyze = article.getTitle()+' '+article.getSummary();
        List<String> phrases = new ArrayList<>();
        if(article.getContent() == null || article.getContent().isBlank()) {
            return phrases;
        }
        List<String> cutToPhrasest = cutToPhrases(article.getContent());

        while (textToAnalyze.length() < 1000){
            int index = findPhrase(cutToPhrasest, phrase);
            if(index == -1) break;
            textToAnalyze += ' ' + cutToPhrasest.get(index);
            phrases.add(cutToPhrasest.get(index));
            cutToPhrasest.remove(index);
        }
        return phrases;

    }

}
