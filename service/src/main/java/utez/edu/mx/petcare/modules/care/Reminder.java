package utez.edu.mx.petcare.modules.care;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import utez.edu.mx.petcare.kernel.BaseEntity;
import utez.edu.mx.petcare.modules.pets.Pet;
import utez.edu.mx.petcare.modules.users.User;

import java.time.Instant;
import java.time.LocalDate;

/** Recordatorio informativo. Puede generarse desde una vacuna, desparasitación, tratamiento o cita (source). */
@Entity
@Table(name = "reminders")
@Getter
@Setter
@NoArgsConstructor
public class Reminder extends BaseEntity {
    public enum Type { VACCINE, DEWORMING, APPOINTMENT, TREATMENT, OTHER }

    public enum Status { PENDING, DONE, DISMISSED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", updatable = false)
    private Pet pet;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Type type;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(name = "due_on", nullable = false)
    private LocalDate dueOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(name = "source_type", length = 20)
    private String sourceType;

    @Column(name = "source_id")
    private Long sourceId;

    @Column(name = "notified_at")
    private Instant notifiedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", updatable = false)
    private User createdBy;
}
