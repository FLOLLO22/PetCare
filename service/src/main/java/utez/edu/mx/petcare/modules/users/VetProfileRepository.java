package utez.edu.mx.petcare.modules.users;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VetProfileRepository extends JpaRepository<VetProfile, Long> {
    boolean existsByLicenseNumberIgnoreCase(String license);

    @EntityGraph(attributePaths = "user")
    Page<VetProfile> findByStatus(VetProfile.Status status, Pageable pageable);

    boolean existsByUserIdAndStatus(Long userId, VetProfile.Status status);
}
