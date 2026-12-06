package stocknewsaggregator.authservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import stocknewsaggregator.authservice.dto.AuthResponse;
import stocknewsaggregator.authservice.dto.LoginRequest;
import stocknewsaggregator.authservice.dto.RegisterRequest;
import stocknewsaggregator.authservice.entity.AppUser;
import stocknewsaggregator.authservice.entity.Role;
import stocknewsaggregator.authservice.repository.UserRepository;
import stocknewsaggregator.authservice.security.JwtService;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthResponse register(RegisterRequest req) {
        if (userRepository.existsByUsername(req.username())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Nazwa użytkownika jest zajęta");
        }
        AppUser user = AppUser.builder()
                .username(req.username())
                .passwordHash(passwordEncoder.encode(req.password()))
                .role(Role.USER)
                .build();
        userRepository.save(user);
        return toResponse(user);
    }

    public AuthResponse login(LoginRequest req) {
        AppUser user = userRepository.findByUsername(req.username())
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Błędny login lub hasło"));
        return toResponse(user);
    }

    private AuthResponse toResponse(AppUser user) {
        String token = jwtService.generateToken(user.getUsername(), user.getRole());
        return new AuthResponse(token, user.getUsername(), user.getRole().name());
    }
}
