package stocknewsaggregator.authservice.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import stocknewsaggregator.authservice.dto.CommentDto;
import stocknewsaggregator.authservice.entity.ArticleComment;
import stocknewsaggregator.authservice.repository.CommentRepository;

import java.util.List;
import java.util.UUID;

/** Komentarze pod artykułami. Autor z nagłówka X-Username, rola z X-Role (od bramki). */
@RestController
@RequestMapping("/api/v1/comments")
@RequiredArgsConstructor
public class CommentController {
    private final CommentRepository repository;

    public record CommentRequest(@NotBlank @Size(max = 2000) String content) {}

    @GetMapping("/article/{articleId}")
    public List<CommentDto> list(@RequestHeader(value = "X-Username", required = false) String username,
                                 @PathVariable UUID articleId) {
        return repository.findByArticleIdOrderByCreatedAtDesc(articleId)
                .stream().map(c -> toDto(c, username)).toList();
    }

    @PostMapping("/article/{articleId}")
    public CommentDto add(@RequestHeader(value = "X-Username", required = false) String username,
                          @PathVariable UUID articleId,
                          @Valid @RequestBody CommentRequest request) {
        String user = requireUser(username);
        ArticleComment saved = repository.save(ArticleComment.builder()
                .username(user)
                .articleId(articleId)
                .content(request.content().trim())
                .build());
        return toDto(saved, user);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@RequestHeader(value = "X-Username", required = false) String username,
                                       @RequestHeader(value = "X-Role", required = false) String role,
                                       @PathVariable UUID id) {
        String user = requireUser(username);
        ArticleComment comment = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nie znaleziono komentarza"));
        boolean admin = "ADMIN".equals(role);
        if (!admin && !comment.getUsername().equals(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Można usunąć tylko własny komentarz");
        }
        repository.delete(comment);
        return ResponseEntity.noContent().build();
    }

    private CommentDto toDto(ArticleComment c, String currentUser) {
        return new CommentDto(c.getId(), c.getUsername(), c.getContent(), c.getCreatedAt(),
                c.getUsername().equals(currentUser));
    }

    private String requireUser(String username) {
        if (username == null || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Brak uwierzytelnienia");
        }
        return username;
    }
}
