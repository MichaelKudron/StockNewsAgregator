package stocknewsaggregator.articleservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Wynik uruchomienia re-processingu (matching + analiza) dla dnia. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ReprocessResultDto {
    private int articles;   // ile artykułów (z powiązaniami) trafiło do przetworzenia
    private String status;  // np. "started" | "nothing"
}
