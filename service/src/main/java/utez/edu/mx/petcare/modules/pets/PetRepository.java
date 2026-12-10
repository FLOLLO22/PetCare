package utez.edu.mx.petcare.modules.pets;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface PetRepository extends JpaRepository<Pet, Long> {
    List<Pet> findByOwnerIdAndActiveOrderByNameAsc(Long ownerId, boolean active);

    long countByOwnerIdAndActiveTrue(Long ownerId);

    /** Mascotas con al menos un permiso vigente para alguna de las clínicas indicadas. */
    @Query("""
            select distinct p from Pet p join fetch p.owner, AccessGrant g
            where g.pet = p and g.clinic.id in :clinicIds and g.revokedAt is null and g.expiresAt > :now and p.active = true
            order by p.name
            """)
    List<Pet> sharedWithClinics(@Param("clinicIds") Collection<Long> clinicIds, @Param("now") Instant now);
}
