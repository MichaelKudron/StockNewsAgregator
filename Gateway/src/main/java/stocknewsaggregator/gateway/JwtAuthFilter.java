package stocknewsaggregator.gateway;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Bramka ról: publiczne odczyty przechodzą bez logowania,
 * ale operacje administracyjne (import, reprocessing, pobieranie/wiązanie/analiza,
 * edycja spółek i aliasów) wymagają ważnego tokenu JWT z rolą ADMIN.
 */
@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    private final SecretKey key;

    public JwtAuthFilter(@Value("${jwt.secret:change-me-in-env-this-is-a-dev-only-secret-at-least-32-bytes-long}") String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        // CORS preflight zawsze przepuszczamy.
        if (request.getMethod() == HttpMethod.OPTIONS) {
            return chain.filter(exchange);
        }

        boolean needsAdmin = requiresAdmin(request);
        boolean needsAuth = needsAdmin || requiresAuth(path);

        // Spróbuj odczytać token (jeśli jest) — na jego podstawie ustawimy X-Username/X-Role.
        Claims claims = null;
        String authHeader = request.getHeaders().getFirst("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            try {
                claims = Jwts.parser().verifyWith(key).build()
                        .parseSignedClaims(authHeader.substring(7)).getPayload();
            } catch (Exception e) {
                claims = null; // nieważny token traktujemy jak brak
            }
        }

        if (needsAuth && claims == null) {
            return unauthorized(exchange);
        }
        if (needsAdmin && !"ADMIN".equals(claims.get("role", String.class))) {
            return forbidden(exchange);
        }

        // Tożsamość zawsze bierzemy z tokenu — usuwamy ewentualne nagłówki od klienta (anty-spoofing),
        // a dla ważnego tokenu wstrzykujemy X-Username/X-Role dla serwisów (np. AuthService).
        final Claims c = claims;
        ServerWebExchange mutated = exchange.mutate().request(r -> r.headers(h -> {
            h.remove("X-Username");
            h.remove("X-Role");
            if (c != null) {
                h.set("X-Username", c.getSubject());
                Object role = c.get("role");
                if (role != null) {
                    h.set("X-Role", role.toString());
                }
            }
        })).build();

        return chain.filter(mutated);
    }

    /** Ścieżki wymagające zalogowania (dowolna rola) — dane własne użytkownika. */
    private boolean requiresAuth(String path) {
        return path.startsWith("/api/v1/watchlist/")
                || path.equals("/api/v1/watchlist")
                || path.startsWith("/api/v1/bookmarks/")
                || path.equals("/api/v1/bookmarks")
                || path.startsWith("/api/v1/comments/")
                || path.equals("/api/v1/comments");
    }

    /** Czy żądanie trafia w endpoint, który ma być tylko dla admina. */
    private boolean requiresAdmin(ServerHttpRequest request) {
        String path = request.getURI().getPath();
        HttpMethod method = request.getMethod();

        // Operacje na danych artykułów uruchamiane ręcznie.
        if (path.startsWith("/api/v1/import/")) {
            return true;
        }
        if (path.equals("/api/v1/article/reprocess")
                || path.equals("/api/v1/article/match")
                || path.equals("/api/v1/article/analyse")
                || path.startsWith("/api/v1/article/fetch")) {
            return true;
        }
        // Kasowanie artykułu (DELETE /api/v1/article/{id}) — tylko admin.
        if (method == HttpMethod.DELETE && path.startsWith("/api/v1/article/")) {
            return true;
        }

        // Edycja słownika spółek, aliasów i mapowań wykresów.
        boolean isWrite = method == HttpMethod.POST
                || method == HttpMethod.PUT
                || method == HttpMethod.DELETE
                || method == HttpMethod.PATCH;
        if (isWrite && (
                path.startsWith("/api/v1/company/")
                        || path.equals("/api/v1/company")
                        || path.startsWith("/api/v1/alias/")
                        || path.equals("/api/v1/alias")
                        || path.startsWith("/api/v1/company-chart-mapping/")
                        || path.equals("/api/v1/company-chart-mapping"))) {
            return true;
        }

        return false;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        return exchange.getResponse().setComplete();
    }

    private Mono<Void> forbidden(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.FORBIDDEN);
        return exchange.getResponse().setComplete();
    }

    @Override
    public int getOrder() {
        // Przed routingiem do serwisów.
        return -1;
    }
}
