package utez.edu.mx.petcare.modules.care;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {
    @EntityGraph(attributePaths = "pet")
    @Query("""
            select r from Reminder r where r.pet.owner.id = :ownerId and r.pet.active = true
              and (:status is null or r.status = :status) and (:to is null or r.dueOn <= :to)
            order by r.dueOn, r.id
            """)
    List<Reminder> forOwner(@Param("ownerId") Long ownerId, @Param("status") Reminder.Status status, @Param("to") LocalDate to);

    List<Reminder> findByPetIdOrderByDueOnAsc(Long petId);

    Optional<Reminder> findFirstBySourceTypeAndSourceId(String sourceType, Long sourceId);

    /** Pendientes que vencen antes de la fecha límite y aún no se notificaron por push. */
    @EntityGraph(attributePaths = {"pet", "pet.owner"})
    @Query("select r from Reminder r where r.status = 'PENDING' and r.notifiedAt is null and r.dueOn <= :limit and r.pet.active = true")
    List<Reminder> dueForNotification(@Param("limit") LocalDate limit);
}
