package utez.edu.mx.petcare.modules.auth;

import jakarta.validation.constraints.*;

import java.util.List;

public final class AuthDtos {
    private AuthDtos() {
    }

    public static final String PASSWORD_REGEX = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$";
    public static final String PASSWORD_MESSAGE = "La contraseña debe tener entre 8 y 72 caracteres e incluir letras y números";

    public record LoginRequest(@NotBlank(message = "El correo es obligatorio") @Email(message = "Correo inválido") String email,
                               @NotBlank(message = "La contraseña es obligatoria") String password) {
    }

    public record RegisterRequest(
            @NotBlank(message = "Tu nombre es obligatorio") @Size(max = 120, message = "Máximo 120 caracteres") String name,
            @NotBlank(message = "El correo es obligatorio") @Email(message = "Correo inválido") @Size(max = 160) String email,
            @NotBlank(message = "La contraseña es obligatoria") @Pattern(regexp = PASSWORD_REGEX, message = PASSWORD_MESSAGE) String password) {
    }

    public record ClinicRole(Long clinicId, String clinicName, String role) {
    }

    /** Lo que el cliente necesita para mostrar menús; los permisos reales se validan en cada endpoint. */
    public record SessionUser(Long id, String name, String email, String role, String vetStatus, List<ClinicRole> clinics) {
    }

    public record SessionResponse(String accessToken, long expiresIn, SessionUser user) {
    }
}
