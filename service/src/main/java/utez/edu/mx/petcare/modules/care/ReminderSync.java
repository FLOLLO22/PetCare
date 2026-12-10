package utez.edu.mx.petcare.modules.care;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import utez.edu.mx.petcare.modules.pets.Pet;
import utez.edu.mx.petcare.modules.users.UserRepository;
import utez.edu.mx.petcare.security.CurrentUser;

import java.time.LocalDate;

/** Mantiene sincronizado el recordatorio generado por un registro (vacuna, desparasitación, tratamiento, cita). */
@Component
@RequiredArgsConstructor
public class ReminderSync {
    private final ReminderRepository reminders;
    private final UserRepository users;
    private final CurrentUser currentUser;

    public void sync(Pet pet, Reminder.Type type, String sourceType, Long sourceId, LocalDate dueOn, String title) {
        Reminder r = reminders.findFirstBySourceTypeAndSourceId(sourceType, sourceId).orElse(null);
        if (dueOn == null) {
            if (r != null && r.getStatus() == Reminder.Status.PENDING) r.setStatus(Reminder.Status.DISMISSED);
            return;
        }
        if (r == null) {
            r = new Reminder();
            r.setPet(pet);
            r.setType(type);
            r.setSourceType(sourceType);
            r.setSourceId(sourceId);
            r.setCreatedBy(users.getReferenceById(currentUser.id()));
        }
        if (!dueOn.equals(r.getDueOn())) r.setNotifiedAt(null);
        r.setDueOn(dueOn);
        r.setTitle(title.length() > 150 ? title.substring(0, 150) : title);
        if (r.getStatus() == Reminder.Status.DISMISSED) r.setStatus(Reminder.Status.PENDING);
        reminders.save(r);
    }

    public void close(String sourceType, Long sourceId) {
        reminders.findFirstBySourceTypeAndSourceId(sourceType, sourceId)
                .filter(r -> r.getStatus() == Reminder.Status.PENDING)
                .ifPresent(r -> r.setStatus(Reminder.Status.DISMISSED));
    }
}
