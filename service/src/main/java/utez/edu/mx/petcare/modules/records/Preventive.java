package utez.edu.mx.petcare.modules.records;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import utez.edu.mx.petcare.modules.users.User;

import java.time.LocalDate;

/** Base de vacunas y desparasitaciones: pueden ser confirmadas por veterinario (VET) o reportadas por el propietario (OWNER). */
@MappedSuperclass
@Getter
@Setter
public abstract class Preventive extends ClinicalRecord {
    public enum Source { OWNER, VET }

    @Column(name = "applied_on", nullable = false)
    private LocalDate appliedOn;

    @Column(name = "next_due_on")
    private LocalDate nextDueOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private Source source;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recorded_by", updatable = false)
    private User recordedBy;

    @Column(length = 500)
    private String notes;
}
