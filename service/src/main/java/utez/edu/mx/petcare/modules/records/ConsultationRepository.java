package utez.edu.mx.petcare.modules.records;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ConsultationRepository extends JpaRepository<Consultation, Long> {
    @EntityGraph(attributePaths = {"vet", "clinic"})
    List<Consultation> findByPetIdOrderByVisitDateDescIdDesc(Long petId);

    @Query("select count(c) from Consultation c where c.clinic.id = :clinicId and c.createdAt >= :from and c.createdAt < :to")
    long countForClinic(@Param("clinicId") Long clinicId, @Param("from") Instant from, @Param("to") Instant to);
}
