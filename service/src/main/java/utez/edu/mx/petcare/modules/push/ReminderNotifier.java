package utez.edu.mx.petcare.modules.push;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import utez.edu.mx.petcare.modules.care.Reminder;
import utez.edu.mx.petcare.modules.care.ReminderRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Cada mañana avisa (sin datos médicos) a quienes tienen recordatorios próximos y activaron las notificaciones. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReminderNotifier {
    private final ReminderRepository reminders;
    private final PushSubscriptionRepository subscriptions;
    private final PushService push;

    @Value("${app.reminders.days-ahead}")
    private int daysAhead;
    @Value("${app.timezone}")
    private String timezone;

    @Scheduled(cron = "0 0 9 * * *", zone = "${app.timezone}")
    @Transactional
    public void notifyDueReminders() {
        if (!push.enabled()) return;
        LocalDate limit = LocalDate.now(ZoneId.of(timezone)).plusDays(daysAhead);
        Map<Long, List<Reminder>> byOwner = new HashMap<>();
        for (Reminder r : reminders.dueForNotification(limit)) {
            byOwner.computeIfAbsent(r.getPet().getOwner().getId(), k -> new ArrayList<>()).add(r);
        }
        int sent = 0;
        for (var e : byOwner.entrySet()) {
            boolean delivered = false;
            for (PushSubscription s : subscriptions.findByUserId(e.getKey())) {
                PushService.Result res = push.send(s);
                if (res == PushService.Result.SENT) delivered = true;
                if (res == PushService.Result.GONE) subscriptions.delete(s);
            }
            if (delivered) {
                sent++;
                e.getValue().forEach(r -> r.setNotifiedAt(Instant.now()));
            }
        }
        log.info("Avisos push de recordatorios enviados a {} persona(s)", sent);
    }
}
