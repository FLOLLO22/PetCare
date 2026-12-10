package utez.edu.mx.petcare.modules.clinics;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClinicRepository extends JpaRepository<Clinic, Long> {
    @Query("select c from Clinic c where (:active is null or c.active = :active) and (:q is null or lower(c.name) like :q)")
    Page<Clinic> search(@Param("q") String q, @Param("active") Boolean active, Pageable pageable);
}
