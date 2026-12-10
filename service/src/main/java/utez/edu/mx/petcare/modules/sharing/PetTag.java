package utez.edu.mx.petcare.modules.sharing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import utez.edu.mx.petcare.kernel.BaseEntity;
import utez.edu.mx.petcare.modules.pets.Pet;

import java.time.Instant;

/**
 * Placa QR de identificación. El token (128 bits aleatorios) es un identificador público impreso en el collar:
 * da acceso solo a la ficha mínima que elija el propietario, nunca al expediente. Se puede regenerar o revocar.
 */
@Entity
@Table(name = "pet_tags")
@Getter
@Setter
@NoArgsConstructor
public class PetTag extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", updatable = false)
    private Pet pet;

    @Column(nullable = false, length = 43, updatable = false)
    private String token;

    @Column(name = "show_photo", nullable = false)
    private boolean showPhoto;

    @Column(name = "show_species", nullable = false)
    private boolean showSpecies = true;

    @Column(name = "emergency_message", length = 255)
    private String emergencyMessage;

    @Column(name = "contact_phone", length = 30)
    private String contactPhone;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    public boolean isActive(Instant now) {
        return revokedAt == null && (expiresAt == null || expiresAt.isAfter(now));
    }
}
