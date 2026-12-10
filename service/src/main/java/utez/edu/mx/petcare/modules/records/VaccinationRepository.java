package utez.edu.mx.petcare.modules.records;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface VaccinationRepository extends JpaRepository<Vaccination, Long> {
    @EntityGraph(attributePaths = {"vet", "clinic", "recordedBy"})
    List<Vaccination> findByPetIdOrderByAppliedOnDescIdDesc(Long petId);

    @Query("select count(v) from Vaccination v where v.clinic.id = :clinicId and v.createdAt >= :from and v.createdAt < :to")
    long countForClinic(@Param("clinicId") Long clinicId, @Param("from") Instant from, @Param("to") Instant to);
}
