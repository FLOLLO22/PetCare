package utez.edu.mx.petcare.modules.push;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.interfaces.ECPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * Envío Web Push con VAPID (RFC 8292). Por privacidad se envía SIN contenido: el Service Worker muestra un aviso
 * genérico ("tienes recordatorios") y los datos solo se ven al abrir la app con sesión. Así ningún dato médico
 * pasa por los servidores de push de terceros (Google, Mozilla, Apple).
 */
@Slf4j
@Service
public class PushService {
    public enum Result { SENT, GONE, FAILED, DISABLED }

    private final String publicKey;
    private final ECPrivateKey privateKey;
    private final String subject;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public PushService(@Value("${app.push.public-key}") String publicKey, @Value("${app.push.private-key}") String privateKey,
                       @Value("${app.push.subject}") String subject) {
        ECPrivateKey pk = null;
        if (!publicKey.isBlank() && !privateKey.isBlank()) {
            try {
                VapidKeys.publicKey(publicKey);
                pk = VapidKeys.privateKey(privateKey);
            } catch (Exception e) {
                log.error("Claves VAPID inválidas; las notificaciones push quedan desactivadas");
            }
        } else {
            log.info("Sin claves VAPID: notificaciones push desactivadas");
        }
        this.publicKey = pk == null ? "" : publicKey;
        this.privateKey = pk;
        this.subject = subject;
    }

    public boolean enabled() {
        return privateKey != null;
    }

    public String publicKey() {
        return publicKey;
    }

    /** Token VAPID firmado con ES256 para el origen del servicio de push. */
    public String vapidJwt(String endpoint) throws Exception {
        URI uri = URI.create(endpoint);
        String audience = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
        JWTClaimsSet claims = new JWTClaimsSet.Builder().audience(audience).subject(subject)
                .expirationTime(Date.from(Instant.now().plus(Duration.ofHours(12)))).build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).type(JOSEObjectType.JWT).build(), claims);
        jwt.sign(new ECDSASigner(privateKey));
        return jwt.serialize();
    }

    public Result send(PushSubscription sub) {
        if (!enabled()) return Result.DISABLED;
        try {
            if (!sub.getEndpoint().startsWith("https://")) return Result.GONE;
            HttpRequest req = HttpRequest.newBuilder(URI.create(sub.getEndpoint()))
                    .timeout(Duration.ofSeconds(15))
                    .header("TTL", "86400")
                    .header("Urgency", "normal")
                    .header("Authorization", "vapid t=" + vapidJwt(sub.getEndpoint()) + ", k=" + publicKey)
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build();
            int status = http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) return Result.GONE;
            if (status >= 200 && status < 300) return Result.SENT;
            log.warn("Servicio de push respondió {}", status);
            return Result.FAILED;
        } catch (Exception e) {
            log.warn("Fallo al enviar push: {}", e.getClass().getSimpleName());
            return Result.FAILED;
        }
    }
}
