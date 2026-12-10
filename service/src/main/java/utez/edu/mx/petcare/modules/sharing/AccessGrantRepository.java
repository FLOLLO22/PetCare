package utez.edu.mx.petcare.modules.sharing;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface AccessGrantRepository extends JpaRepository<AccessGrant, Long> {
    @Query("""
            select g from AccessGrant g join fetch g.clinic
            where g.pet.id = :petId and g.clinic.id in :clinicIds and g.revokedAt is null and g.expiresAt > :now
              and g.clinic.active = true
            order by g.id
            """)
    List<AccessGrant> activeFor(@Param("petId") Long petId, @Param("clinicIds") Collection<Long> clinicIds, @Param("now") Instant now);

    @EntityGraph(attributePaths = "clinic")
    List<AccessGrant> findByPetIdOrderByCreatedAtDesc(Long petId);
}
