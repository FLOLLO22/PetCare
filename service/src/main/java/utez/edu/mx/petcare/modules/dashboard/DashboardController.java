package utez.edu.mx.petcare.modules.dashboard;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import utez.edu.mx.petcare.audit.AuditLog;
import utez.edu.mx.petcare.audit.AuditRepository;
import utez.edu.mx.petcare.kernel.ApiResponse;
import utez.edu.mx.petcare.kernel.PageResponse;
import utez.edu.mx.petcare.modules.care.*;
import utez.edu.mx.petcare.modules.pets.PetRepository;
import utez.edu.mx.petcare.modules.sharing.PetAccessService;
import utez.edu.mx.petcare.security.CurrentUser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DashboardController {
    private final PetRepository pets;
    private final ReminderRepository reminders;
    private final AppointmentRepository appointments;
    private final AuditRepository auditRepository;
    private final PetAccessService access;
    private final CurrentUser currentUser;
    @Value("${app.timezone}")
    private String timezone;

    public record Summary(long pets, long overdueReminders, List<CareController.ReminderView> upcomingReminders,
                          List<CareController.AppointmentView> upcomingAppointments) {
    }

    public record AuditView(Long id, String actorName, String action, String entityType, String details, Instant createdAt) {
    }

    @GetMapping("/dashboard")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<Summary>> summary() {
        Long uid = currentUser.id();
        LocalDate today = LocalDate.now(ZoneId.of(timezone));
        List<Reminder> pending = reminders.forOwner(uid, Reminder.Status.PENDING, today.plusDays(30));
        long overdue = pending.stream().filter(r -> r.getDueOn().isBefore(today)).count();
        return ApiResponse.ok(new Summary(pets.countByOwnerIdAndActiveTrue(uid), overdue,
                pending.stream().limit(8).map(CareController.ReminderView::of).toList(),
                appointments.upcomingForOwner(uid, Instant.now()).stream().limit(5).map(CareController.AppointmentView::of).toList()));
    }

    /** Transparencia: el propietario ve quién consultó, registró o corrigió información de su mascota. */
    @GetMapping("/pets/{petId}/activity")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<PageResponse<AuditView>>> activity(@PathVariable Long petId, @RequestParam(defaultValue = "0") int page) {
        access.owner(petId);
        return ApiResponse.ok(PageResponse.of(auditRepository.findByPetId(petId,
                PageRequest.of(Math.max(page, 0), 25, Sort.by(Sort.Direction.DESC, "createdAt", "id"))), this::view));
    }

    private AuditView view(AuditLog a) {
        return new AuditView(a.getId(), a.getActor() == null ? "Sistema" : a.getActor().getName(), a.getAction(), a.getEntityType(),
                a.getDetails(), a.getCreatedAt());
    }
}
