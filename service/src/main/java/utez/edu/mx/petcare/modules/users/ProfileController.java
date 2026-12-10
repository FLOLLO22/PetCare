package utez.edu.mx.petcare.modules.users;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.kernel.ApiResponse;
import utez.edu.mx.petcare.modules.auth.AuthDtos;
import utez.edu.mx.petcare.modules.auth.AuthService;
import utez.edu.mx.petcare.security.CurrentUser;

@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {
    private final UserRepository users;
    private final VetProfileRepository vets;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final CurrentUser currentUser;

    public record ProfileRequest(@NotBlank(message = "El nombre es obligatorio") @Size(max = 120, message = "Máximo 120 caracteres") String name,
                                 @Size(max = 30, message = "Máximo 30 caracteres") @Pattern(regexp = "^[0-9+()\\-\\s]*$", message = "Teléfono inválido") String phone) {
    }

    public record PasswordRequest(@NotBlank(message = "Escribe tu contraseña actual") String currentPassword,
                                  @NotBlank @Pattern(regexp = AuthDtos.PASSWORD_REGEX, message = AuthDtos.PASSWORD_MESSAGE) String newPassword) {
    }

    public record VetRequest(@NotBlank(message = "Indica tu cédula profesional") @Size(max = 40) @Pattern(regexp = "^[A-Za-z0-9-]+$", message = "Cédula inválida") String licenseNumber,
                             @Size(max = 120, message = "Máximo 120 caracteres") String specialty) {
    }

    public record ProfileView(AuthDtos.SessionUser session, String phone, String licenseNumber, String specialty) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<ProfileView>> me() {
        return ApiResponse.ok(view(me(currentUser.id())));
    }

    /** El teléfono es opcional; solo lo ven los profesionales con permiso vigente sobre alguna mascota. */
    @PutMapping
    @Transactional
    public ResponseEntity<ApiResponse<ProfileView>> update(@Valid @RequestBody ProfileRequest req) {
        User u = me(currentUser.id());
        u.setName(req.name().trim());
        u.setPhone(req.phone() == null || req.phone().isBlank() ? null : req.phone().trim());
        return ApiResponse.ok(view(u));
    }

    @PutMapping("/password")
    @Transactional
    public ResponseEntity<ApiResponse<Object>> password(@Valid @RequestBody PasswordRequest req) {
        User u = me(currentUser.id());
        if (!passwordEncoder.matches(req.currentPassword(), u.getPasswordHash())) throw ApiException.badRequest("La contraseña actual no es correcta");
        u.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        authService.revokeAll(u.getId());
        return ApiResponse.ok(null);
    }

    /** Solicitud de perfil profesional: queda PENDIENTE hasta que la plataforma valide la cédula. */
    @PostMapping("/vet")
    @Transactional
    public ResponseEntity<ApiResponse<ProfileView>> requestVet(@Valid @RequestBody VetRequest req) {
        User u = me(currentUser.id());
        VetProfile v = vets.findById(u.getId()).orElse(null);
        if (v != null && v.getStatus() == VetProfile.Status.VERIFIED) throw ApiException.conflict("Tu perfil profesional ya está verificado");
        String license = req.licenseNumber().trim().toUpperCase();
        if ((v == null || !license.equalsIgnoreCase(v.getLicenseNumber())) && vets.existsByLicenseNumberIgnoreCase(license)) {
            throw ApiException.conflict("Esa cédula ya está registrada");
        }
        if (v == null) {
            v = new VetProfile();
            v.setUser(u);
        }
        v.setLicenseNumber(license);
        v.setSpecialty(req.specialty() == null || req.specialty().isBlank() ? null : req.specialty().trim());
        v.setStatus(VetProfile.Status.PENDING);
        vets.save(v);
        return ApiResponse.ok(view(u));
    }

    private User me(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.unauthorized("Sesión no válida"));
    }

    private ProfileView view(User u) {
        VetProfile v = vets.findById(u.getId()).orElse(null);
        return new ProfileView(authService.sessionUser(u), u.getPhone(), v == null ? null : v.getLicenseNumber(),
                v == null ? null : v.getSpecialty());
    }
}
