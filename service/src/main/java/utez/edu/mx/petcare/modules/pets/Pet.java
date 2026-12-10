package utez.edu.mx.petcare.modules.pets;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import utez.edu.mx.petcare.kernel.BaseEntity;
import utez.edu.mx.petcare.modules.users.User;

import java.time.LocalDate;

/** La mascota es la raíz del expediente médico: todos los registros clínicos cuelgan de ella. */
@Entity
@Table(name = "pets")
@Getter
@Setter
@NoArgsConstructor
public class Pet extends BaseEntity {
    public enum Species { DOG, CAT, BIRD, RABBIT, RODENT, REPTILE, OTHER }

    public enum Sex { MALE, FEMALE, UNKNOWN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", updatable = false)
    private User owner;

    @Column(nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Species species;

    @Column(length = 80)
    private String breed;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(name = "birth_date_estimated", nullable = false)
    private boolean birthDateEstimated;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Sex sex;

    @Column(length = 80)
    private String color;

    @Column(name = "distinguishing_marks", length = 500)
    private String distinguishingMarks;

    @Column(length = 40)
    private String microchip;

    @Column(name = "photo_key", length = 80)
    private String photoKey;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    private long version;
}
