package utez.edu.mx.petcare.modules.pets;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class PetDtos {
    private PetDtos() {
    }

    public record PetRequest(
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 80, message = "Máximo 80 caracteres") String name,
            @NotNull(message = "Selecciona la especie") Pet.Species species,
            @Size(max = 80, message = "Máximo 80 caracteres") String breed,
            @PastOrPresent(message = "La fecha no puede ser futura") LocalDate birthDate,
            Boolean birthDateEstimated,
            @NotNull(message = "Selecciona el sexo") Pet.Sex sex,
            @Size(max = 80, message = "Máximo 80 caracteres") String color,
            @Size(max = 500, message = "Máximo 500 caracteres") String distinguishingMarks,
            @Size(max = 40, message = "Máximo 40 caracteres") @Pattern(regexp = "^[A-Za-z0-9-]*$", message = "Solo letras, números y guiones") String microchip,
            Long version) {
    }

    public record WeightRequest(
            @NotNull(message = "Indica el peso") @DecimalMin(value = "0.01", message = "Debe ser mayor a 0")
            @DecimalMax(value = "999.99", message = "Valor demasiado grande") @Digits(integer = 3, fraction = 2, message = "Máximo 2 decimales") BigDecimal weightKg,
            @NotNull(message = "Indica la fecha") @PastOrPresent(message = "La fecha no puede ser futura") LocalDate measuredOn,
            Long clinicId) {
    }

    public record WeightView(Long id, BigDecimal weightKg, LocalDate measuredOn, String source, String recordedBy, String clinicName) {
    }

    /** ownerName/ownerPhone solo se incluyen para profesionales con acceso (para contactar al propietario). */
    public record PetView(Long id, String name, Pet.Species species, String breed, LocalDate birthDate,
                         Boolean birthDateEstimated, Pet.Sex sex, String color, String distinguishingMarks,
                         String microchip, boolean hasPhoto, boolean active, BigDecimal currentWeightKg,
                         LocalDate currentWeightOn, boolean mine, String ownerName, String ownerPhone, long version,
                         Instant updatedAt) {
    }
}
