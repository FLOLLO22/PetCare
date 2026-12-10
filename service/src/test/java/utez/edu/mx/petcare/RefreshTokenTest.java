package utez.edu.mx.petcare;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.sql.Timestamp;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Rotación del refresh token, margen de reutilización de 20 s y cierre de sesión. */
class RefreshTokenTest extends TestSupport {

    private static final String COOKIE = "pc_refresh";


    private String loginCookie() throws Exception {
        Session u = register("Ana López");
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"secreto123\"}".formatted(u.email())))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie(COOKIE).getValue();
    }

    @Test
    void refreshRotaYLaReutilizacionFueraDelMargenCierraTodasLasSesiones() throws Exception {
        String original = loginCookie();
        String nuevo = mvc.perform(post("/api/auth/refresh").cookie(new Cookie(COOKIE, original)))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie(COOKIE).getValue();
        assertNotEquals(original, nuevo);
        // Reintento inmediato (petición cancelada por una recarga): se tolera dentro del margen.
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie(COOKIE, original))).andExpect(status().isOk());
        jdbc.update("update refresh_tokens set revoked_at = ? where revoked_at is not null", Timestamp.from(Instant.now().minusSeconds(60)));
        // Fuera del margen se considera robo: 401 y se cierran todas las sesiones, incluida la nueva.
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie(COOKIE, original))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie(COOKIE, nuevo))).andExpect(status().isUnauthorized());
    }

    @Test
    void unTokenCerradoConLogoutNoSeRenuevaNiDentroDelMargen() throws Exception {
        String token = loginCookie();
        mvc.perform(post("/api/auth/logout").cookie(new Cookie(COOKIE, token))).andExpect(status().isOk());
        mvc.perform(post("/api/auth/refresh").cookie(new Cookie(COOKIE, token))).andExpect(status().isUnauthorized());
    }

}
