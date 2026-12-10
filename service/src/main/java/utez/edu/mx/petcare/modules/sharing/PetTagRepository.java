package utez.edu.mx.petcare.modules.sharing;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PetTagRepository extends JpaRepository<PetTag, Long> {
    Optional<PetTag> findFirstByPetIdAndRevokedAtIsNullOrderByIdDesc(Long petId);

    @EntityGraph(attributePaths = "pet")
    Optional<PetTag> findByToken(String token);
}
