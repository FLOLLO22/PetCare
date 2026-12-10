package utez.edu.mx.petcare.modules.users;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import utez.edu.mx.petcare.kernel.BaseEntity;

import java.time.Instant;

/** Perfil profesional. Solo un perfil VERIFIED (validado por el administrador de plataforma) puede registrar información clínica. */
@Entity
@Table(name = "vet_profiles")
@Getter
@Setter
@NoArgsConstructor
public class VetProfile extends BaseEntity {
    public enum Status { PENDING, VERIFIED, REJECTED }

    @Id
    @Column(name = "user_id")
    private Long userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "license_number", nullable = false, length = 40)
    private String licenseNumber;

    @Column(length = 120)
    private String specialty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;
}
