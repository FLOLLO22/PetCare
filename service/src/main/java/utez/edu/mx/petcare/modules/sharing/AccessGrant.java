package utez.edu.mx.petcare.modules.sharing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import utez.edu.mx.petcare.modules.clinics.Clinic;
import utez.edu.mx.petcare.modules.pets.Pet;
import utez.edu.mx.petcare.modules.users.User;

import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Autorización temporal y revocable del propietario a una clínica sobre secciones concretas del expediente. */
@Entity
@Table(name = "access_grants")
@Getter
@Setter
@NoArgsConstructor
public class AccessGrant {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", updatable = false)
    private Pet pet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clinic_id", updatable = false)
    private Clinic clinic;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "granted_by", updatable = false)
    private User grantedBy;

    @Column(nullable = false, length = 100)
    private String scopes;

    @Column(name = "can_write", nullable = false)
    private boolean canWrite;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Set<Section> sections() {
        return scopes == null || scopes.isBlank() ? EnumSet.noneOf(Section.class)
                : Arrays.stream(scopes.split(",")).map(Section::valueOf).collect(Collectors.toCollection(() -> EnumSet.noneOf(Section.class)));
    }

    public void setSections(Set<Section> sections) {
        this.scopes = sections.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }

    public boolean isActive(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now);
    }
}
