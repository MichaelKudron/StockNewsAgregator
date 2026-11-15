package stocknewsaggregator.articleservice;

import io.netty.channel.ChannelOption;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@SpringBootApplication
@EnableScheduling
public class ArticleServiceApplication {
	@Bean
	public WebClient webClient(){
		// Analiza przez LLM (Bielik) bywa wolna — dajemy hojny response timeout,
		// żeby połączenie nie padało w trakcie generowania. Większy bufor na dużą
		// listę spółek (750) w odpowiedzi /company/matching.
		HttpClient httpClient = HttpClient.create()
				.option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 10_000)
				.responseTimeout(Duration.ofMinutes(6));

		return WebClient.builder()
				.clientConnector(new ReactorClientHttpConnector(httpClient))
				.codecs(cfg -> cfg.defaultCodecs().maxInMemorySize(16 * 1024 * 1024))
				.build();
	};
	public static void main(String[] args) {
		SpringApplication.run(ArticleServiceApplication.class, args);
	}

}
