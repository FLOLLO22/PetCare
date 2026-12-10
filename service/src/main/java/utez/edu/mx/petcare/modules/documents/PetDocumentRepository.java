package utez.edu.mx.petcare.modules.documents;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PetDocumentRepository extends JpaRepository<PetDocument, Long> {
    @EntityGraph(attributePaths = {"uploadedBy", "clinic"})
    List<PetDocument> findByPetIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long petId);
}
