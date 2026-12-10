package utez.edu.mx.petcare.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limitador en memoria por clave (ventana deslizante). Suficiente para una sola instancia;
 * si se escala a varias instancias habría que moverlo a un almacenamiento compartido.
 */
@Component
public class RateLimiter {
    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();

    /** Registra un intento y devuelve false si se superó el límite. */
    public boolean tryAcquire(String key, int max, Duration window) {
        Instant now = Instant.now();
        Deque<Instant> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst().isBefore(now.minus(window))) {
                q.pollFirst();
            }
            if (q.size() >= max) {
                return false;
            }
            q.addLast(now);
            return true;
        }
    }

    public void reset(String key) {
        hits.remove(key);
    }
}
