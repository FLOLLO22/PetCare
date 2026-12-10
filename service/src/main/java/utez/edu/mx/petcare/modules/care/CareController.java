package utez.edu.mx.petcare.modules.care;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.kernel.ApiResponse;
import utez.edu.mx.petcare.modules.clinics.Clinic;
import utez.edu.mx.petcare.modules.clinics.ClinicRepository;
import utez.edu.mx.petcare.modules.sharing.PetAccessService;
import utez.edu.mx.petcare.modules.sharing.PetAccessService.Access;
import utez.edu.mx.petcare.modules.users.UserRepository;
import utez.edu.mx.petcare.security.CurrentUser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/** Citas y recordatorios. Son informativos: no sustituyen las indicaciones del veterinario. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CareController {
    private final AppointmentRepository appointments;
    private final ReminderRepository reminders;
    private final ReminderSync reminderSync;
    private final ClinicRepository clinics;
    private final UserRepository users;
    private final PetAccessService access;
    private final CurrentUser currentUser;
    @org.springframework.beans.factory.annotation.Value("${app.timezone}")
    private String timezone;

    public record AppointmentRequest(
            @NotNull(message = "Indica fecha y hora") @Future(message = "La cita debe ser en el futuro") Instant scheduledAt,
            @NotBlank(message = "Indica el motivo") @Size(max = 255, message = "Máximo 255 caracteres") String reason,
            Long clinicId,
            @Size(max = 150, message = "Máximo 150 caracteres") String place) {
    }

    public record StatusRequest(@NotNull(message = "Indica el estado") Appointment.Status status, Long version) {
    }

    public record AppointmentView(Long id, Long petId, String petName, Instant scheduledAt, String reason, Long clinicId,
                                  String clinicName, String place, Appointment.Status status, long version) {
        public static AppointmentView of(Appointment a) {
            return new AppointmentView(a.getId(), a.getPet().getId(), a.getPet().getName(), a.getScheduledAt(), a.getReason(),
                    a.getClinic() == null ? null : a.getClinic().getId(), a.getClinic() == null ? null : a.getClinic().getName(),
                    a.getPlace(), a.getStatus(), a.getVersion());
        }
    }

    public record ReminderRequest(
            @NotBlank(message = "Escribe el recordatorio") @Size(max = 150, message = "Máximo 150 caracteres") String title,
            @NotNull(message = "Indica la fecha") LocalDate dueOn,
            @NotNull(message = "Indica el tipo") Reminder.Type type) {
    }

    public record ReminderStatusRequest(@NotNull Reminder.Status status) {
    }

    public record ReminderView(Long id, Long petId, String petName, Reminder.Type type, String title, LocalDate dueOn,
                               Reminder.Status status, boolean automatic) {
        public static ReminderView of(Reminder r) {
            return new ReminderView(r.getId(), r.getPet().getId(), r.getPet().getName(), r.getType(), r.getTitle(), r.getDueOn(),
                    r.getStatus(), r.getSourceType() != null);
        }
    }

    // ---- Citas ----

    @GetMapping("/pets/{petId}/appointments")
    @Transactional
    public ResponseEntity<ApiResponse<List<AppointmentView>>> list(@PathVariable Long petId) {
        access.read(petId, null, null);
        return ApiResponse.ok(appointments.findByPetIdOrderByScheduledAtDesc(petId).stream().map(AppointmentView::of).toList());
    }

    @GetMapping("/appointments/upcoming")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<AppointmentView>>> upcoming() {
        return ApiResponse.ok(appointments.upcomingForOwner(currentUser.id(), Instant.now()).stream().map(AppointmentView::of).toList());
    }

    /** El propietario registra citas de sus mascotas; un veterinario con permiso de registro puede agendar seguimiento. */
    @PostMapping("/pets/{petId}/appointments")
    @Transactional
    public ResponseEntity<ApiResponse<AppointmentView>> create(@PathVariable Long petId, @Valid @RequestBody AppointmentRequest req) {
        Access a = access.ownerOrVetWrite(petId, utez.edu.mx.petcare.modules.sharing.Section.CONSULTATIONS, null);
        Appointment ap = new Appointment();
        ap.setPet(a.pet());
        ap.setScheduledAt(req.scheduledAt());
        ap.setReason(req.reason().trim());
        Long clinicId = a.owner() ? req.clinicId() : a.clinicId();
        if (clinicId != null) {
            Clinic c = clinics.findById(clinicId).filter(Clinic::isActive).orElseThrow(() -> ApiException.badRequest("Clínica no válida"));
            ap.setClinic(c);
        }
        ap.setPlace(req.place() == null || req.place().isBlank() ? null : req.place().trim());
        ap.setCreatedBy(users.getReferenceById(a.actorId()));
        appointments.save(ap);
        reminderSync.sync(a.pet(), Reminder.Type.APPOINTMENT, "APPOINTMENT", ap.getId(),
                LocalDate.ofInstant(ap.getScheduledAt(), ZoneId.of(timezone)), "Cita: " + ap.getReason());
        return ApiResponse.created(AppointmentView.of(ap));
    }

    @PatchMapping("/appointments/{id}/status")
    @Transactional
    public ResponseEntity<ApiResponse<AppointmentView>> status(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        Appointment ap = appointments.findById(id).orElseThrow(() -> ApiException.notFound("Cita no encontrada"));
        access.owner(ap.getPet().getId());
        if (req.version() == null || req.version() != ap.getVersion()) {
            throw ApiException.conflict("La cita cambió desde otro dispositivo. Recarga para ver su estado actual.");
        }
        ap.setStatus(req.status());
        if (req.status() != Appointment.Status.SCHEDULED) reminderSync.close("APPOINTMENT", ap.getId());
        appointments.flush();
        return ApiResponse.ok(AppointmentView.of(ap));
    }

    // ---- Recordatorios (solo propietario) ----

    @GetMapping("/reminders")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<ReminderView>>> reminders(@RequestParam(required = false) Reminder.Status status,
                                                                    @RequestParam(required = false) Integer days) {
        LocalDate to = days == null ? null : LocalDate.now(ZoneId.of(timezone)).plusDays(Math.min(Math.max(days, 0), 366));
        return ApiResponse.ok(reminders.forOwner(currentUser.id(), status, to).stream().limit(200).map(ReminderView::of).toList());
    }

    @PostMapping("/pets/{petId}/reminders")
    @Transactional
    public ResponseEntity<ApiResponse<ReminderView>> createReminder(@PathVariable Long petId, @Valid @RequestBody ReminderRequest req) {
        Access a = access.owner(petId);
        Reminder r = new Reminder();
        r.setPet(a.pet());
        r.setType(req.type());
        r.setTitle(req.title().trim());
        r.setDueOn(req.dueOn());
        r.setCreatedBy(users.getReferenceById(a.actorId()));
        reminders.save(r);
        return ApiResponse.created(ReminderView.of(r));
    }

    @PatchMapping("/reminders/{id}")
    @Transactional
    public ResponseEntity<ApiResponse<ReminderView>> updateReminder(@PathVariable Long id, @Valid @RequestBody ReminderStatusRequest req) {
        Reminder r = reminders.findById(id).orElseThrow(() -> ApiException.notFound("Recordatorio no encontrado"));
        access.owner(r.getPet().getId());
        r.setStatus(req.status());
        return ApiResponse.ok(ReminderView.of(r));
    }
}
