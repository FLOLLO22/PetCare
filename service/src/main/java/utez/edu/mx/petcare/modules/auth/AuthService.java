package utez.edu.mx.petcare.modules.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.modules.auth.AuthDtos.*;
import utez.edu.mx.petcare.modules.clinics.ClinicMembershipRepository;
import utez.edu.mx.petcare.modules.users.*;
import utez.edu.mx.petcare.security.*;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final Duration REUSE_LEEWAY = Duration.ofSeconds(20);
    private final UserRepository users;
    private final VetProfileRepository vetProfiles;
    private final ClinicMembershipRepository memberships;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RateLimiter rateLimiter;

    @Value("${app.refresh.days}")
    private long refreshDays;
    @Value("${app.ratelimit.login-per-15min}")
    private int loginLimit;
    @Value("${app.ratelimit.register-per-hour}")
    private int registerLimit;

    public record Issued(SessionResponse session, String refreshToken) {
    }

    @Transactional
    public Issued register(RegisterRequest req, String ip) {
        if (!rateLimiter.tryAcquire("register:" + ip, registerLimit, Duration.ofHours(1))) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Demasiados registros desde esta red. Intenta más tarde.");
        }
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("Ya existe una cuenta con ese correo");
        }
        User u = new User();
        u.setName(req.name().trim());
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        users.save(u);
        return issue(u);
    }

    @Transactional
    public Issued login(LoginRequest req, String ip) {
        String email = req.email().trim().toLowerCase();
        String key = "login:" + ip + ":" + email;
        if (!rateLimiter.tryAcquire(key, loginLimit, Duration.ofMinutes(15))) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos. Espera unos minutos.");
        }
        User u = users.findByEmailIgnoreCase(email).filter(x -> passwordEncoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Correo o contraseña incorrectos"));
        if (!u.isActive()) throw ApiException.forbidden("Tu cuenta está desactivada");
        rateLimiter.reset(key);
        return issue(u);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Issued refresh(String raw) {
        if (raw == null || raw.isBlank()) throw ApiException.unauthorized("Sesión expirada");
        RefreshToken stored = refreshTokens.findByHash(Tokens.sha256(raw)).orElseThrow(() -> ApiException.unauthorized("Sesión expirada"));
        Instant now = Instant.now();
        if (stored.getRevokedAt() != null) {
            // Margen de reutilización: una petición de renovación cancelada (recarga, cambio de red) puede dejar
            // al navegador con el token recién rotado. Dentro de este margen se trata como reintento legítimo;
            // fuera de él se considera robo y se cierran todas las sesiones.
            if (stored.getRevokedAt().isAfter(now.minus(REUSE_LEEWAY)) && stored.getExpiresAt().isAfter(now) && stored.getUser().isActive()) {
                return issue(stored.getUser());
            }
            refreshTokens.deleteAllForUser(stored.getUser().getId());
            throw ApiException.unauthorized("Sesión expirada");
        }
        stored.setRevokedAt(now);
        if (stored.getExpiresAt().isBefore(now) || !stored.getUser().isActive()) throw ApiException.unauthorized("Sesión expirada");
        return issue(stored.getUser());
    }

    @Transactional
    public void logout(String raw) {
        if (raw != null && !raw.isBlank()) {
            refreshTokens.deleteByHash(Tokens.sha256(raw));
        }
    }

    @Transactional
    public void revokeAll(Long userId) {
        refreshTokens.deleteAllForUser(userId);
    }

    @Transactional(readOnly = true)
    public SessionUser sessionUser(User u) {
        String vet = vetProfiles.findById(u.getId()).map(v -> v.getStatus().name()).orElse(null);
        var clinics = memberships.findByUserIdAndActiveTrue(u.getId()).stream()
                .filter(m -> m.getClinic().isActive())
                .map(m -> new ClinicRole(m.getClinic().getId(), m.getClinic().getName(), m.getRole().name())).toList();
        return new SessionUser(u.getId(), u.getName(), u.getEmail(), u.getRole().name(), vet, clinics);
    }

    @Scheduled(cron = "0 25 3 * * *")
    @Transactional
    public void purgeExpired() {
        refreshTokens.deleteExpired(Instant.now().minus(1, ChronoUnit.DAYS));
    }

    private Issued issue(User u) {
        String raw = Tokens.random();
        RefreshToken t = new RefreshToken();
        t.setUser(u);
        t.setTokenHash(Tokens.sha256(raw));
        t.setExpiresAt(Instant.now().plus(refreshDays, ChronoUnit.DAYS));
        refreshTokens.save(t);
        return new Issued(new SessionResponse(jwtService.createAccessToken(u), jwtService.accessSeconds(), sessionUser(u)), raw);
    }
}
