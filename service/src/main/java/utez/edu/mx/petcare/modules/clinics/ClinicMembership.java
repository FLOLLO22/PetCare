package utez.edu.mx.petcare.modules.clinics;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import utez.edu.mx.petcare.kernel.BaseEntity;
import utez.edu.mx.petcare.modules.users.User;

@Entity
@Table(name = "clinic_memberships")
@Getter
@Setter
@NoArgsConstructor
public class ClinicMembership extends BaseEntity {
    public enum Role { CLINIC_ADMIN, VET }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clinic_id")
    private Clinic clinic;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private boolean active = true;
}
