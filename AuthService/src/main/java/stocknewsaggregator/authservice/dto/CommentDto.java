package stocknewsaggregator.authservice.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record CommentDto(
        UUID id,
        String username,
        String content,
        LocalDateTime createdAt,
        boolean mine
) {}
