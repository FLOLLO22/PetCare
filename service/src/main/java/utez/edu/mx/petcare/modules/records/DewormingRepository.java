package utez.edu.mx.petcare.modules.records;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface DewormingRepository extends JpaRepository<Deworming, Long> {
    @EntityGraph(attributePaths = {"vet", "clinic", "recordedBy"})
    List<Deworming> findByPetIdOrderByAppliedOnDescIdDesc(Long petId);
}
