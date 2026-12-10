package utez.edu.mx.petcare.audit;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import utez.edu.mx.petcare.modules.users.UserRepository;

import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditRepository repository;
    private final UserRepository users;

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Long actorId, String action, String entityType, Long entityId, Long petId, Long clinicId, String details) {
        AuditLog a = new AuditLog();
        a.setActor(actorId == null ? null : users.getReferenceById(actorId));
        a.setAction(action);
        a.setEntityType(entityType);
        a.setEntityId(entityId);
        a.setPetId(petId);
        a.setClinicId(clinicId);
        a.setDetails(details == null ? null : details.length() > 4000 ? details.substring(0, 3997) + "…" : details);
        repository.save(a);
    }

    /** Describe un cambio campo por campo ("campo: antes → después") para correcciones auditadas. */
    public static String diff(Map<String, Object> before, Map<String, Object> after, String reason) {
        String changes = after.entrySet().stream()
                .filter(e -> !java.util.Objects.equals(String.valueOf(before.get(e.getKey())), String.valueOf(e.getValue())))
                .map(e -> e.getKey() + ": \"" + before.get(e.getKey()) + "\" → \"" + e.getValue() + "\"")
                .collect(Collectors.joining("; "));
        return "Motivo: " + reason + (changes.isEmpty() ? " (sin cambios de contenido)" : ". Cambios: " + changes);
    }
}
