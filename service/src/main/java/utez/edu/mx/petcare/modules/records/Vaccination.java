package utez.edu.mx.petcare.modules.records;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "vaccinations")
@Getter
@Setter
@NoArgsConstructor
public class Vaccination extends Preventive {
    @Column(nullable = false, length = 120)
    private String vaccine;

    @Column(length = 60)
    private String batch;
}
