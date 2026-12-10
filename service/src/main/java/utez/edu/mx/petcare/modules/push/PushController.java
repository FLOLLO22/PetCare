package utez.edu.mx.petcare.modules.push;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.kernel.ApiResponse;
import utez.edu.mx.petcare.security.CurrentUser;
import utez.edu.mx.petcare.security.Tokens;

import java.util.Map;

/** Suscripciones push. Solo se crean después de que la persona concede el permiso en su navegador. */
@RestController
@RequestMapping("/api/push")
@RequiredArgsConstructor
public class PushController {
    private final PushSubscriptionRepository repository;
    private final PushService push;
    private final CurrentUser currentUser;

    public record SubscriptionRequest(@NotBlank @Size(max = 1000) String endpoint,
                                      @NotBlank @Size(max = 200) String p256dh,
                                      @NotBlank @Size(max = 100) String auth) {
    }

    public record EndpointRequest(@NotBlank @Size(max = 1000) String endpoint) {
    }

    @GetMapping("/public-key")
    public ResponseEntity<ApiResponse<Map<String, Object>>> publicKey() {
        return ApiResponse.ok(Map.of("enabled", push.enabled(), "publicKey", push.publicKey()));
    }

    @GetMapping("/status")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Map<String, Object>>> status() {
        return ApiResponse.ok(Map.of("enabled", push.enabled(), "devices", repository.countByUserId(currentUser.id())));
    }

    @PostMapping("/subscriptions")
    @Transactional
    public ResponseEntity<ApiResponse<Object>> subscribe(@Valid @RequestBody SubscriptionRequest req) {
        if (!push.enabled()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Las notificaciones no están configuradas en el servidor");
        if (!req.endpoint().startsWith("https://")) throw ApiException.badRequest("Suscripción inválida");
        String hash = Tokens.sha256(req.endpoint());
        PushSubscription s = repository.findByEndpointHash(hash).orElseGet(PushSubscription::new);
        s.setUserId(currentUser.id());
        s.setEndpoint(req.endpoint());
        s.setEndpointHash(hash);
        s.setP256dh(req.p256dh());
        s.setAuth(req.auth());
        repository.save(s);
        return ApiResponse.created(null);
    }

    @PostMapping("/unsubscribe")
    @Transactional
    public ResponseEntity<ApiResponse<Object>> unsubscribe(@Valid @RequestBody EndpointRequest req) {
        repository.findByEndpointHash(Tokens.sha256(req.endpoint()))
                .filter(s -> s.getUserId().equals(currentUser.id()))
                .ifPresent(repository::delete);
        return ApiResponse.ok(null);
    }

    @PostMapping("/test")
    @Transactional
    public ResponseEntity<ApiResponse<Map<String, Integer>>> test() {
        int sent = 0;
        for (PushSubscription s : repository.findByUserId(currentUser.id())) {
            PushService.Result r = push.send(s);
            if (r == PushService.Result.SENT) sent++;
            if (r == PushService.Result.GONE) repository.delete(s);
        }
        return ApiResponse.ok(Map.of("sent", sent));
    }
}
