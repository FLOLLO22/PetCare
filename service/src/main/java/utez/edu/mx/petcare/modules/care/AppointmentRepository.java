package utez.edu.mx.petcare.modules.care;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    @EntityGraph(attributePaths = {"clinic", "pet"})
    List<Appointment> findByPetIdOrderByScheduledAtDesc(Long petId);

    @EntityGraph(attributePaths = {"clinic", "pet"})
    @Query("""
            select a from Appointment a where a.pet.owner.id = :ownerId and a.pet.active = true and a.status = 'SCHEDULED'
              and a.scheduledAt >= :from order by a.scheduledAt
            """)
    List<Appointment> upcomingForOwner(@Param("ownerId") Long ownerId, @Param("from") Instant from);
}
