package utez.edu.mx.petcare.modules.records;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "dewormings")
@Getter
@Setter
@NoArgsConstructor
public class Deworming extends Preventive {
    public enum Kind { INTERNAL, EXTERNAL, BOTH }

    @Column(nullable = false, length = 120)
    private String product;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Kind kind;
}
