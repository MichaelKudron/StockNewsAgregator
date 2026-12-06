package stocknewsaggregator.authservice.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import stocknewsaggregator.authservice.entity.WatchlistItem;
import stocknewsaggregator.authservice.repository.WatchlistRepository;

import java.util.List;

/**
 * Obserwowane spółki użytkownika. Nazwę użytkownika wstrzykuje bramka w nagłówku
 * X-Username (po walidacji tokenu JWT) — tu już ufamy, że żądanie jest uwierzytelnione.
 */
@RestController
@RequestMapping("/api/v1/watchlist")
@RequiredArgsConstructor
public class WatchlistController {
    private final WatchlistRepository repository;

    @GetMapping
    public List<String> list(@RequestHeader(value = "X-Username", required = false) String username) {
        String user = requireUser(username);
        return repository.findByUsernameOrderByCreatedAtDesc(user)
                .stream().map(WatchlistItem::getCompanyIsin).toList();
    }

    @PutMapping("/{isin}")
    public ResponseEntity<Void> add(@RequestHeader(value = "X-Username", required = false) String username,
                                    @PathVariable String isin) {
        String user = requireUser(username);
        if (!repository.existsByUsernameAndCompanyIsin(user, isin)) {
            repository.save(WatchlistItem.builder().username(user).companyIsin(isin).build());
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{isin}")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<Void> remove(@RequestHeader(value = "X-Username", required = false) String username,
                                       @PathVariable String isin) {
        String user = requireUser(username);
        repository.deleteByUsernameAndCompanyIsin(user, isin);
        return ResponseEntity.noContent().build();
    }

    private String requireUser(String username) {
        if (username == null || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Brak uwierzytelnienia");
        }
        return username;
    }
}
