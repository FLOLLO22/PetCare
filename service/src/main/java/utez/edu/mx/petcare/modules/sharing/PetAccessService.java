package utez.edu.mx.petcare.modules.sharing;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import utez.edu.mx.petcare.audit.AuditService;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.modules.clinics.ClinicMembershipRepository;
import utez.edu.mx.petcare.modules.pets.Pet;
import utez.edu.mx.petcare.modules.pets.PetRepository;
import utez.edu.mx.petcare.security.CurrentUser;

import java.time.Instant;
import java.util.List;

/**
 * Punto único de autorización sobre expedientes. Reglas:
 * - Propietario: lectura total de sus mascotas; escritura solo de información "reportada por el propietario".
 * - Veterinario: solo si es miembro activo, con perfil VERIFICADO, de una clínica con permiso vigente del
 *   propietario que incluya la sección; para escribir el permiso debe permitir registro.
 * - Administrador de plataforma y de clínica: sin acceso a expedientes por su rol.
 * Quien no tiene acceso recibe 404, para no revelar que la mascota existe.
 */
@Service
@RequiredArgsConstructor
public class PetAccessService {
    private final PetRepository pets;
    private final AccessGrantRepository grants;
    private final ClinicMembershipRepository memberships;
    private final CurrentUser currentUser;
    private final AuditService audit;

    /** Resultado de una autorización: quién accede y, si es profesional, en nombre de qué clínica. */
    public record Access(Pet pet, boolean owner, Long clinicId, Long actorId) {
        public boolean professional() {
            return !owner;
        }
    }

    public Access owner(Long petId) {
        Pet p = find(petId);
        if (!p.getOwner().getId().equals(currentUser.id())) throw notFound();
        return new Access(p, true, null, currentUser.id());
    }

    /** Lectura de una sección (null = solo datos básicos de identificación de la mascota). */
    public Access read(Long petId, Section section, Long clinicHint) {
        Pet p = find(petId);
        Long uid = currentUser.id();
        if (p.getOwner().getId().equals(uid)) return new Access(p, true, null, uid);
        AccessGrant g = vetGrant(p, section, false, clinicHint);
        audit.record(uid, "RECORD_VIEWED", section == null ? "PET" : section.name(), null, p.getId(), g.getClinic().getId(), null);
        return new Access(p, false, g.getClinic().getId(), uid);
    }

    /** Escritura de información clínica por un veterinario autorizado. */
    public Access vetWrite(Long petId, Section section, Long clinicHint) {
        Pet p = find(petId);
        AccessGrant g = vetGrant(p, section, true, clinicHint);
        return new Access(p, false, g.getClinic().getId(), currentUser.id());
    }

    /** Escritura permitida al propietario (dato "reportado") o al veterinario con permiso de registro. */
    public Access ownerOrVetWrite(Long petId, Section section, Long clinicHint) {
        Pet p = find(petId);
        if (p.getOwner().getId().equals(currentUser.id())) return new Access(p, true, null, currentUser.id());
        AccessGrant g = vetGrant(p, section, true, clinicHint);
        return new Access(p, false, g.getClinic().getId(), currentUser.id());
    }

    private AccessGrant vetGrant(Pet p, Section section, boolean write, Long clinicHint) {
        List<Long> clinics = memberships.activeVetClinicIds(currentUser.id());
        if (clinicHint != null) clinics = clinics.contains(clinicHint) ? List.of(clinicHint) : List.of();
        if (clinics.isEmpty() || !p.isActive()) throw notFound();
        List<AccessGrant> active = grants.activeFor(p.getId(), clinics, Instant.now());
        if (active.isEmpty()) throw notFound();
        return active.stream()
                .filter(g -> section == null || g.sections().contains(section))
                .filter(g -> !write || g.isCanWrite())
                .findFirst()
                .orElseThrow(() -> ApiException.forbidden(write
                        ? "El propietario no autorizó a tu clínica a registrar información en esta sección"
                        : "El propietario no compartió esta sección con tu clínica"));
    }

    private Pet find(Long id) {
        return pets.findById(id).orElseThrow(PetAccessService::notFound);
    }

    private static ApiException notFound() {
        return ApiException.notFound("Mascota no encontrada");
    }
}
