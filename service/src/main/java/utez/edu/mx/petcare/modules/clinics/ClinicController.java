package utez.edu.mx.petcare.modules.clinics;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import utez.edu.mx.petcare.audit.AuditService;
import utez.edu.mx.petcare.kernel.*;
import utez.edu.mx.petcare.modules.records.ConsultationRepository;
import utez.edu.mx.petcare.modules.records.VaccinationRepository;
import utez.edu.mx.petcare.modules.users.*;
import utez.edu.mx.petcare.security.CurrentUser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Administración de clínicas:
 * - Administrador de plataforma: alta de clínicas, validación de cédulas y asignación del administrador de cada clínica.
 * - Administrador de clínica: datos básicos de su clínica y altas/bajas de sus veterinarios.
 * Ninguno de estos roles da acceso a expedientes.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ClinicController {
    private final ClinicRepository clinics;
    private final ClinicMembershipRepository memberships;
    private final UserRepository users;
    private final VetProfileRepository vets;
    private final ConsultationRepository consultations;
    private final VaccinationRepository vaccinations;
    private final CurrentUser currentUser;
    private final AuditService audit;
    @Value("${app.timezone}")
    private String timezone;

    public record ClinicRequest(@NotBlank(message = "El nombre es obligatorio") @Size(max = 150, message = "Máximo 150 caracteres") String name,
                                @Size(max = 255, message = "Máximo 255 caracteres") String address,
                                @Size(max = 30, message = "Máximo 30 caracteres") @Pattern(regexp = "^[0-9+()\\-\\s]*$", message = "Teléfono inválido") String phone,
                                Boolean active) {
    }

    public record ClinicView(Long id, String name, String address, String phone, boolean active) {
        static ClinicView of(Clinic c) {
            return new ClinicView(c.getId(), c.getName(), c.getAddress(), c.getPhone(), c.isActive());
        }
    }

    public record MemberRequest(@NotBlank(message = "Indica el correo") @Email(message = "Correo inválido") String email,
                                @NotNull(message = "Indica el rol") ClinicMembership.Role role) {
    }

    public record MemberView(Long id, Long userId, String name, String email, ClinicMembership.Role role, boolean active, String vetStatus) {
    }

    public record VetView(Long userId, String name, String email, String licenseNumber, String specialty, VetProfile.Status status, Instant createdAt) {
    }

    public record ReviewRequest(@NotNull VetProfile.Status status) {
    }

    public record Stats(Long clinicId, String clinicName, LocalDate from, LocalDate to, long consultations, long vaccinations, long activeVets) {
    }

    // ---------- Administrador de plataforma ----------

    @GetMapping("/admin/clinics")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<PageResponse<ClinicView>>> list(@RequestParam(required = false) String q,
                                                                     @RequestParam(required = false) Integer page) {
        String like = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase() + "%";
        return ApiResponse.ok(PageResponse.of(clinics.search(like, null, Pages.of(page, 20, Sort.by("name"))), ClinicView::of));
    }

    @PostMapping("/admin/clinics")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<ClinicView>> create(@Valid @RequestBody ClinicRequest req) {
        Clinic c = new Clinic();
        apply(c, req);
        clinics.save(c);
        audit.record(currentUser.id(), "CLINIC_CREATED", "CLINIC", c.getId(), null, c.getId(), c.getName());
        return ApiResponse.created(ClinicView.of(c));
    }

    @PutMapping("/admin/clinics/{id}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<ClinicView>> update(@PathVariable Long id, @Valid @RequestBody ClinicRequest req) {
        Clinic c = clinics.findById(id).orElseThrow(() -> ApiException.notFound("Clínica no encontrada"));
        apply(c, req);
        if (req.active() != null) c.setActive(req.active());
        audit.record(currentUser.id(), "CLINIC_UPDATED", "CLINIC", id, null, id, c.getName() + (c.isActive() ? "" : " (inactiva)"));
        return ApiResponse.ok(ClinicView.of(c));
    }

    @GetMapping("/admin/vets")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<PageResponse<VetView>>> vets(@RequestParam(defaultValue = "PENDING") VetProfile.Status status,
                                                                  @RequestParam(required = false) Integer page) {
        return ApiResponse.ok(PageResponse.of(vets.findByStatus(status, Pages.of(page, 20, Sort.by("createdAt"))),
                v -> new VetView(v.getUserId(), v.getUser().getName(), v.getUser().getEmail(), v.getLicenseNumber(),
                        v.getSpecialty(), v.getStatus(), v.getCreatedAt())));
    }

    @PostMapping("/admin/vets/{userId}/review")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Transactional
    public ResponseEntity<ApiResponse<Object>> review(@PathVariable Long userId, @Valid @RequestBody ReviewRequest req) {
        if (req.status() == VetProfile.Status.PENDING) throw ApiException.badRequest("Elige verificar o rechazar");
        VetProfile v = vets.findById(userId).orElseThrow(() -> ApiException.notFound("Perfil no encontrado"));
        v.setStatus(req.status());
        v.setReviewedBy(users.getReferenceById(currentUser.id()));
        v.setReviewedAt(Instant.now());
        audit.record(currentUser.id(), "VET_" + req.status().name(), "VET_PROFILE", userId, null, null, v.getLicenseNumber());
        return ApiResponse.ok(null);
    }

    // ---------- Miembros (plataforma o administrador de la clínica) ----------

    @GetMapping("/clinics/{id}/members")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<MemberView>>> members(@PathVariable Long id) {
        requireClinicAdmin(id);
        return ApiResponse.ok(memberships.findByClinicIdOrderByRoleAscIdAsc(id).stream().map(m -> new MemberView(m.getId(),
                m.getUser().getId(), m.getUser().getName(), m.getUser().getEmail(), m.getRole(), m.isActive(),
                vets.findById(m.getUser().getId()).map(v -> v.getStatus().name()).orElse(null))).toList());
    }

    /** El administrador de plataforma asigna CLINIC_ADMIN; el de clínica agrega veterinarios con cédula verificada. */
    @PostMapping("/clinics/{id}/members")
    @Transactional
    public ResponseEntity<ApiResponse<Object>> addMember(@PathVariable Long id, @Valid @RequestBody MemberRequest req) {
        Clinic c = requireClinicAdmin(id);
        boolean platform = currentUser.role() == Role.PLATFORM_ADMIN;
        if (req.role() == ClinicMembership.Role.CLINIC_ADMIN && !platform) {
            throw ApiException.forbidden("Solo la administración de la plataforma asigna administradores de clínica");
        }
        User u = users.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.badRequest("No existe una cuenta con ese correo. Pide a la persona que se registre primero."));
        if (req.role() == ClinicMembership.Role.VET && !vets.existsByUserIdAndStatus(u.getId(), VetProfile.Status.VERIFIED)) {
            throw ApiException.badRequest("La persona debe tener su cédula profesional verificada antes de unirse como veterinario");
        }
        ClinicMembership m = memberships.findByClinicIdAndUserIdAndRole(id, u.getId(), req.role()).orElseGet(ClinicMembership::new);
        m.setClinic(c);
        m.setUser(u);
        m.setRole(req.role());
        m.setActive(true);
        memberships.save(m);
        audit.record(currentUser.id(), "MEMBER_ADDED", "CLINIC", id, null, id, u.getEmail() + " como " + req.role());
        return ApiResponse.created(null);
    }

    @PatchMapping("/clinics/{clinicId}/members/{memberId}")
    @Transactional
    public ResponseEntity<ApiResponse<Object>> setMemberActive(@PathVariable Long clinicId, @PathVariable Long memberId,
                                                               @RequestParam boolean active) {
        requireClinicAdmin(clinicId);
        ClinicMembership m = memberships.findById(memberId).filter(x -> x.getClinic().getId().equals(clinicId))
                .orElseThrow(() -> ApiException.notFound("Miembro no encontrado"));
        if (m.getUser().getId().equals(currentUser.id())) throw ApiException.badRequest("No puedes desactivarte a ti mismo");
        m.setActive(active);
        audit.record(currentUser.id(), active ? "MEMBER_ACTIVATED" : "MEMBER_DEACTIVATED", "CLINIC", clinicId, null, clinicId, m.getUser().getEmail());
        return ApiResponse.ok(null);
    }

    @PutMapping("/clinics/{id}")
    @Transactional
    public ResponseEntity<ApiResponse<ClinicView>> updateOwnClinic(@PathVariable Long id, @Valid @RequestBody ClinicRequest req) {
        Clinic c = requireClinicAdmin(id);
        apply(c, req);
        return ApiResponse.ok(ClinicView.of(c));
    }

    /** Indicadores agregados (sin datos de pacientes) para administradores y veterinarios de la clínica. */
    @GetMapping("/clinics/{id}/stats")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Stats>> stats(@PathVariable Long id,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Clinic c = clinics.findById(id).orElseThrow(() -> ApiException.notFound("Clínica no encontrada"));
        if (!memberships.existsByClinicIdAndUserIdAndActiveTrue(id, currentUser.id()) && currentUser.role() != Role.PLATFORM_ADMIN) {
            throw ApiException.notFound("Clínica no encontrada");
        }
        ZoneId zone = ZoneId.of(timezone);
        LocalDate end = to == null ? LocalDate.now(zone) : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (end.isBefore(start) || start.plusDays(366).isBefore(end)) throw ApiException.badRequest("Rango de fechas inválido (máximo 366 días)");
        Instant f = start.atStartOfDay(zone).toInstant();
        Instant t = end.plusDays(1).atStartOfDay(zone).toInstant();
        long activeVets = memberships.findByClinicIdOrderByRoleAscIdAsc(id).stream()
                .filter(m -> m.isActive() && m.getRole() == ClinicMembership.Role.VET).count();
        return ApiResponse.ok(new Stats(id, c.getName(), start, end, consultations.countForClinic(id, f, t),
                vaccinations.countForClinic(id, f, t), activeVets));
    }

    private Clinic requireClinicAdmin(Long clinicId) {
        Clinic c = clinics.findById(clinicId).orElseThrow(() -> ApiException.notFound("Clínica no encontrada"));
        if (currentUser.role() == Role.PLATFORM_ADMIN) return c;
        if (!c.isActive() || !memberships.existsByClinicIdAndUserIdAndRoleAndActiveTrue(clinicId, currentUser.id(), ClinicMembership.Role.CLINIC_ADMIN)) {
            throw ApiException.notFound("Clínica no encontrada");
        }
        return c;
    }

    private static void apply(Clinic c, ClinicRequest req) {
        c.setName(req.name().trim());
        c.setAddress(req.address() == null || req.address().isBlank() ? null : req.address().trim());
        c.setPhone(req.phone() == null || req.phone().isBlank() ? null : req.phone().trim());
    }
}
