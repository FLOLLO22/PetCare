package utez.edu.mx.petcare.modules.pets;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WeightRecordRepository extends JpaRepository<WeightRecord, Long> {
    @EntityGraph(attributePaths = {"recordedBy", "clinic"})
    List<WeightRecord> findTop50ByPetIdOrderByMeasuredOnDescIdDesc(Long petId);

    Optional<WeightRecord> findFirstByPetIdOrderByMeasuredOnDescIdDesc(Long petId);
}
