package utez.edu.mx.petcare.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditRepository extends JpaRepository<AuditLog, Long> {
    @EntityGraph(attributePaths = "actor")
    Page<AuditLog> findByPetId(Long petId, Pageable pageable);

    long countByPetIdAndAction(Long petId, String action);
}
