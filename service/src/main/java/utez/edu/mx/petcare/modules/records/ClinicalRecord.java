package utez.edu.mx.petcare.modules.records;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import utez.edu.mx.petcare.kernel.BaseEntity;
import utez.edu.mx.petcare.modules.clinics.Clinic;
import utez.edu.mx.petcare.modules.pets.Pet;
import utez.edu.mx.petcare.modules.users.User;

/** Campos comunes a todo registro clínico: mascota, clínica y profesional responsables, y versión para correcciones. */
@MappedSuperclass
@Getter
@Setter
public abstract class ClinicalRecord extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", updatable = false)
    private Pet pet;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "clinic_id", updatable = false)
    private Clinic clinic;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vet_id", updatable = false)
    private User vet;

    @Version
    private long version;
}
