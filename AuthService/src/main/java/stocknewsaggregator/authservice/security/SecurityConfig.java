package stocknewsaggregator.authservice.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Uwierzytelnienie tych ścieżek robi bramka (JWT) i podaje X-Username;
                        // AuthService ufa bramce (jest jedynym wejściem), więc je przepuszcza.
                        .requestMatchers(
                                "/api/v1/auth/**",
                                "/api/v1/watchlist/**",
                                "/api/v1/bookmarks/**",
                                "/api/v1/comments/**",
                                "/actuator/**",
                                // bez tego błędy (400/404/409) są przekierowywane na /error,
                                // który — niezabezpieczony kontekstem — zwracałby mylące 403
                                "/error").permitAll()
                        .anyRequest().authenticated());
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
