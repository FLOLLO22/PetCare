package utez.edu.mx.petcare.modules.clinics;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClinicMembershipRepository extends JpaRepository<ClinicMembership, Long> {
    @EntityGraph(attributePaths = "clinic")
    List<ClinicMembership> findByUserIdAndActiveTrue(Long userId);

    @EntityGraph(attributePaths = "user")
    List<ClinicMembership> findByClinicIdOrderByRoleAscIdAsc(Long clinicId);

    Optional<ClinicMembership> findByClinicIdAndUserIdAndRole(Long clinicId, Long userId, ClinicMembership.Role role);

    /** Clínicas activas donde el usuario es veterinario activo y su perfil profesional está verificado. */
    @Query("""
            select m.clinic.id from ClinicMembership m, VetProfile v
            where m.user.id = :userId and m.role = 'VET' and m.active = true and m.clinic.active = true
              and v.userId = m.user.id and v.status = 'VERIFIED'
            """)
    List<Long> activeVetClinicIds(@Param("userId") Long userId);

    boolean existsByClinicIdAndUserIdAndRoleAndActiveTrue(Long clinicId, Long userId, ClinicMembership.Role role);

    boolean existsByClinicIdAndUserIdAndActiveTrue(Long clinicId, Long userId);
}
