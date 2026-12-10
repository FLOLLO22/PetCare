package utez.edu.mx.petcare.modules.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import utez.edu.mx.petcare.kernel.ApiResponse;
import utez.edu.mx.petcare.modules.auth.AuthDtos.*;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AuthController {
    static final String COOKIE = "pc_refresh";
    private final AuthService auth;

    @Value("${app.cookie.secure}")
    private boolean secureCookie;
    @Value("${app.refresh.days}")
    private long refreshDays;

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<Map<String, String>>> health() {
        return ApiResponse.ok(Map.of("status", "UP"));
    }

    @PostMapping("/auth/register")
    public ResponseEntity<ApiResponse<SessionResponse>> register(@Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        return withCookie("Cuenta creada", auth.register(req, http.getRemoteAddr()));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<ApiResponse<SessionResponse>> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        return withCookie("Bienvenido", auth.login(req, http.getRemoteAddr()));
    }

    @PostMapping("/auth/refresh")
    public ResponseEntity<ApiResponse<SessionResponse>> refresh(@CookieValue(name = COOKIE, required = false) String token) {
        return withCookie("Sesión renovada", auth.refresh(token));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<ApiResponse<Object>> logout(@CookieValue(name = COOKIE, required = false) String token) {
        auth.logout(token);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())
                .body(new ApiResponse<>("Sesión cerrada", null, false, 200));
    }

    private ResponseEntity<ApiResponse<SessionResponse>> withCookie(String msg, AuthService.Issued issued) {
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie(issued.refreshToken(), Duration.ofDays(refreshDays)).toString())
                .body(new ApiResponse<>(msg, issued.session(), false, 200));
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(secureCookie).sameSite("Strict")
                .path("/api/auth").maxAge(maxAge).build();
    }
}

