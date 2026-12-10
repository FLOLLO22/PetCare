package utez.edu.mx.petcare.modules.sharing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import utez.edu.mx.petcare.audit.AuditService;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.kernel.ApiResponse;
import utez.edu.mx.petcare.modules.clinics.Clinic;
import utez.edu.mx.petcare.modules.clinics.ClinicRepository;
import utez.edu.mx.petcare.modules.pets.Pet;
import utez.edu.mx.petcare.modules.users.UserRepository;
import utez.edu.mx.petcare.security.CurrentUser;
import utez.edu.mx.petcare.security.Tokens;
import utez.edu.mx.petcare.storage.StorageService;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SharingController {
    private final AccessGrantRepository grants;
    private final PetTagRepository tags;
    private final ClinicRepository clinics;
    private final UserRepository users;
    private final PetAccessService access;
    private final CurrentUser currentUser;
    private final AuditService audit;
    private final StorageService storage;

    @Value("${app.public-url}")
    private String publicUrl;

    // ---------- Permisos para clínicas ----------

    public record GrantRequest(@NotNull(message = "Selecciona la clínica") Long clinicId,
                               @NotEmpty(message = "Selecciona al menos una sección") Set<Section> sections,
                               Boolean canWrite,
                               @NotNull(message = "Indica la vigencia") @Min(value = 1, message = "Mínimo 1 día") @Max(value = 365, message = "Máximo 365 días") Integer days) {
    }

    public record GrantView(Long id, Long clinicId, String clinicName, Set<Section> sections, boolean canWrite,
                            Instant expiresAt, Instant revokedAt, boolean active, Instant createdAt) {
        static GrantView of(AccessGrant g, Instant now) {
            return new GrantView(g.getId(), g.getClinic().getId(), g.getClinic().getName(), g.sections(), g.isCanWrite(),
                    g.getExpiresAt(), g.getRevokedAt(), g.isActive(now), g.getCreatedAt());
        }
    }

    public record ClinicOption(Long id, String name, String address) {
    }

    /** Directorio de clínicas activas para elegir con quién compartir. */
    @GetMapping("/clinics")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<ClinicOption>>> clinicDirectory(@RequestParam(required = false) String q) {
        String like = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase() + "%";
        return ApiResponse.ok(clinics.search(like, true, org.springframework.data.domain.PageRequest.of(0, 50, Sort.by("name")))
                .map(c -> new ClinicOption(c.getId(), c.getName(), c.getAddress())).getContent());
    }

    @GetMapping("/pets/{petId}/grants")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<GrantView>>> list(@PathVariable Long petId) {
        access.owner(petId);
        Instant now = Instant.now();
        return ApiResponse.ok(grants.findByPetIdOrderByCreatedAtDesc(petId).stream().map(g -> GrantView.of(g, now)).toList());
    }

    @PostMapping("/pets/{petId}/grants")
    @Transactional
    public ResponseEntity<ApiResponse<GrantView>> grant(@PathVariable Long petId, @Valid @RequestBody GrantRequest req) {
        Pet pet = access.owner(petId).pet();
        Clinic clinic = clinics.findById(req.clinicId()).filter(Clinic::isActive)
                .orElseThrow(() -> ApiException.badRequest("La clínica no existe o está inactiva"));
        AccessGrant g = new AccessGrant();
        g.setPet(pet);
        g.setClinic(clinic);
        g.setGrantedBy(users.getReferenceById(currentUser.id()));
        g.setSections(req.sections());
        g.setCanWrite(Boolean.TRUE.equals(req.canWrite()));
        g.setExpiresAt(Instant.now().plus(req.days(), ChronoUnit.DAYS));
        grants.save(g);
        audit.record(currentUser.id(), "ACCESS_GRANTED", "GRANT", g.getId(), petId, clinic.getId(),
                "Secciones: " + g.getScopes() + (g.isCanWrite() ? " · con registro" : " · solo lectura") + " · " + req.days() + " días");
        return ApiResponse.created(GrantView.of(g, Instant.now()));
    }

    @PostMapping("/grants/{id}/revoke")
    @Transactional
    public ResponseEntity<ApiResponse<GrantView>> revoke(@PathVariable Long id) {
        AccessGrant g = grants.findById(id).orElseThrow(() -> ApiException.notFound("Permiso no encontrado"));
        access.owner(g.getPet().getId());
        if (g.getRevokedAt() == null) {
            g.setRevokedAt(Instant.now());
            audit.record(currentUser.id(), "ACCESS_REVOKED", "GRANT", id, g.getPet().getId(), g.getClinic().getId(), null);
        }
        return ApiResponse.ok(GrantView.of(g, Instant.now()));
    }

    // ---------- QR de identificación ----------

    public record TagRequest(Boolean showPhoto, Boolean showSpecies,
                             @Size(max = 255, message = "Máximo 255 caracteres") String emergencyMessage,
                             @Size(max = 30, message = "Máximo 30 caracteres") @Pattern(regexp = "^[0-9+()\\-\\s]*$", message = "Teléfono inválido") String contactPhone,
                             @Min(value = 1, message = "Mínimo 1 día") @Max(value = 3650, message = "Máximo 10 años") Integer days) {
    }

    public record TagView(Long id, String url, boolean showPhoto, boolean showSpecies, String emergencyMessage,
                          String contactPhone, Instant expiresAt, boolean active) {
    }

    public record PublicTag(String name, Pet.Species species, boolean hasPhoto, String emergencyMessage, String contactPhone) {
    }

    @GetMapping("/pets/{petId}/tag")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<TagView>> getTag(@PathVariable Long petId) {
        access.owner(petId);
        return ApiResponse.ok(tags.findFirstByPetIdAndRevokedAtIsNullOrderByIdDesc(petId).map(this::tagView).orElse(null));
    }

    /** Crea o actualiza la placa. regenerate=true revoca el código anterior (los QR impresos dejan de funcionar). */
    @PutMapping("/pets/{petId}/tag")
    @Transactional
    public ResponseEntity<ApiResponse<TagView>> saveTag(@PathVariable Long petId, @RequestParam(defaultValue = "false") boolean regenerate,
                                                        @Valid @RequestBody TagRequest req) {
        Pet pet = access.owner(petId).pet();
        PetTag tag = tags.findFirstByPetIdAndRevokedAtIsNullOrderByIdDesc(petId).orElse(null);
        if (tag != null && regenerate) {
            tag.setRevokedAt(Instant.now());
            tag = null;
        }
        boolean created = tag == null;
        if (created) {
            tag = new PetTag();
            tag.setPet(pet);
            tag.setToken(Tokens.random().substring(0, 22)); // 22 caracteres base64url ≈ 128 bits
        }
        tag.setShowPhoto(Boolean.TRUE.equals(req.showPhoto()));
        tag.setShowSpecies(!Boolean.FALSE.equals(req.showSpecies()));
        tag.setEmergencyMessage(req.emergencyMessage() == null || req.emergencyMessage().isBlank() ? null : req.emergencyMessage().trim());
        tag.setContactPhone(req.contactPhone() == null || req.contactPhone().isBlank() ? null : req.contactPhone().trim());
        tag.setExpiresAt(req.days() == null ? null : Instant.now().plus(req.days(), ChronoUnit.DAYS));
        tags.save(tag);
        audit.record(currentUser.id(), created ? "TAG_CREATED" : "TAG_UPDATED", "TAG", tag.getId(), petId, null, null);
        return ApiResponse.ok(tagView(tag));
    }

    @DeleteMapping("/pets/{petId}/tag")
    @Transactional
    public ResponseEntity<ApiResponse<Object>> revokeTag(@PathVariable Long petId) {
        access.owner(petId);
        tags.findFirstByPetIdAndRevokedAtIsNullOrderByIdDesc(petId).ifPresent(t -> {
            t.setRevokedAt(Instant.now());
            audit.record(currentUser.id(), "TAG_REVOKED", "TAG", t.getId(), petId, null, null);
        });
        return ApiResponse.ok(null);
    }

    /** Página pública del QR: solo nombre y lo que el propietario eligió mostrar. Sin datos médicos. */
    @GetMapping("/public/tags/{token}")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<PublicTag>> publicTag(@PathVariable String token) {
        PetTag t = activeTag(token);
        Pet p = t.getPet();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ApiResponse<>("Operación exitosa",
                new PublicTag(p.getName(), t.isShowSpecies() ? p.getSpecies() : null, t.isShowPhoto() && p.getPhotoKey() != null,
                        t.getEmergencyMessage(), t.getContactPhone()), false, 200));
    }

    @GetMapping("/public/tags/{token}/photo")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> publicPhoto(@PathVariable String token) {
        PetTag t = activeTag(token);
        if (!t.isShowPhoto() || t.getPet().getPhotoKey() == null) throw ApiException.notFound("Sin fotografía");
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
                .body(storage.load(t.getPet().getPhotoKey()));
    }

    private PetTag activeTag(String token) {
        if (token == null || !token.matches("^[A-Za-z0-9_-]{22}$")) throw ApiException.notFound("Código no válido");
        return tags.findByToken(token).filter(t -> t.isActive(Instant.now()) && t.getPet().isActive())
                .orElseThrow(() -> ApiException.notFound("Este código no está activo"));
    }

    private TagView tagView(PetTag t) {
        return new TagView(t.getId(), publicUrl + "/#/p/" + t.getToken(), t.isShowPhoto(), t.isShowSpecies(),
                t.getEmergencyMessage(), t.getContactPhone(), t.getExpiresAt(), t.isActive(Instant.now()));
    }
}
