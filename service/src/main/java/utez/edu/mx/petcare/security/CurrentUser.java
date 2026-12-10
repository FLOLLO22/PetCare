package utez.edu.mx.petcare.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.modules.users.Role;

@Component
public class CurrentUser {
    private Jwt jwt() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw ApiException.unauthorized("Sesión no válida");
        }
        return jwt;
    }

    public Long id() {
        return Long.valueOf(jwt().getSubject());
    }

    public Role role() {
        return Role.valueOf(jwt().getClaimAsString(JwtService.CLAIM_ROLE));
    }
}
