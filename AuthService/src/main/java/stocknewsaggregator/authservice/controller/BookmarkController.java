package stocknewsaggregator.authservice.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import stocknewsaggregator.authservice.entity.Bookmark;
import stocknewsaggregator.authservice.repository.BookmarkRepository;

import java.util.List;
import java.util.UUID;

/** Zapisane artykuły użytkownika (nazwa użytkownika z nagłówka X-Username od bramki). */
@RestController
@RequestMapping("/api/v1/bookmarks")
@RequiredArgsConstructor
public class BookmarkController {
    private final BookmarkRepository repository;

    @GetMapping
    public List<UUID> list(@RequestHeader(value = "X-Username", required = false) String username) {
        String user = requireUser(username);
        return repository.findByUsernameOrderByCreatedAtDesc(user)
                .stream().map(Bookmark::getArticleId).toList();
    }

    @PutMapping("/{articleId}")
    public ResponseEntity<Void> add(@RequestHeader(value = "X-Username", required = false) String username,
                                    @PathVariable UUID articleId) {
        String user = requireUser(username);
        if (!repository.existsByUsernameAndArticleId(user, articleId)) {
            repository.save(Bookmark.builder().username(user).articleId(articleId).build());
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{articleId}")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<Void> remove(@RequestHeader(value = "X-Username", required = false) String username,
                                       @PathVariable UUID articleId) {
        String user = requireUser(username);
        repository.deleteByUsernameAndArticleId(user, articleId);
        return ResponseEntity.noContent().build();
    }

    private String requireUser(String username) {
        if (username == null || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Brak uwierzytelnienia");
        }
        return username;
    }
}
