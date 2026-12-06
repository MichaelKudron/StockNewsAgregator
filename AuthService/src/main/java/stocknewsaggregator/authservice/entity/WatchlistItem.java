package stocknewsaggregator.authservice.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/** Spółka obserwowana przez użytkownika (ISIN spółki). */
@Entity
@Table(
        name = "watchlist_item",
        uniqueConstraints = @UniqueConstraint(columnNames = {"username", "company_isin"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WatchlistItem {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String username;

    @Column(name = "company_isin", nullable = false, length = 20)
    private String companyIsin;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
