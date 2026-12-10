package utez.edu.mx.petcare.modules.records;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class RecordDtos {
    private RecordDtos() {
    }

    private static final String REASON_MSG = "Explica el motivo de la corrección";

    public record VaccinationRequest(
            @NotBlank(message = "Indica la vacuna") @Size(max = 120, message = "Máximo 120 caracteres") String vaccine,
            @Size(max = 60, message = "Máximo 60 caracteres") String batch,
            @NotNull(message = "Indica la fecha de aplicación") @PastOrPresent(message = "No puede ser futura") LocalDate appliedOn,
            LocalDate nextDueOn,
            @Size(max = 500, message = "Máximo 500 caracteres") String notes,
            Long clinicId,
            /* Solo en correcciones */ @Size(max = 500) String amendReason, Long version) {
    }

    public record DewormingRequest(
            @NotBlank(message = "Indica el producto") @Size(max = 120, message = "Máximo 120 caracteres") String product,
            @NotNull(message = "Indica el tipo") Deworming.Kind kind,
            @NotNull(message = "Indica la fecha de aplicación") @PastOrPresent(message = "No puede ser futura") LocalDate appliedOn,
            LocalDate nextDueOn,
            @Size(max = 500, message = "Máximo 500 caracteres") String notes,
            Long clinicId, @Size(max = 500) String amendReason, Long version) {
    }

    public record ConsultationRequest(
            @NotNull(message = "Indica la fecha") @PastOrPresent(message = "No puede ser futura") LocalDate visitDate,
            @NotBlank(message = "Indica el motivo") @Size(max = 255, message = "Máximo 255 caracteres") String reason,
            @Size(max = 2000, message = "Máximo 2000 caracteres") String observations,
            @Size(max = 2000, message = "Máximo 2000 caracteres") String diagnosis,
            @DecimalMin(value = "0.01", message = "Peso inválido") @DecimalMax(value = "999.99", message = "Peso inválido") BigDecimal weightKg,
            @DecimalMin(value = "30.0", message = "Temperatura fuera de rango") @DecimalMax(value = "45.0", message = "Temperatura fuera de rango") BigDecimal temperatureC,
            Long clinicId, @Size(max = 500) String amendReason, Long version) {
    }

    public record TreatmentRequest(
            Long consultationId,
            @NotBlank(message = "Describe el tratamiento") @Size(max = 255, message = "Máximo 255 caracteres") String description,
            @Size(max = 2000, message = "Máximo 2000 caracteres") String instructions,
            @NotNull(message = "Indica la fecha de inicio") LocalDate startOn,
            LocalDate endOn,
            LocalDate followUpOn,
            Long clinicId, @Size(max = 500) String amendReason, Long version) {
    }

    /** confirmed = registrado por un veterinario; si es false, es información reportada por el propietario. */
    public record VaccinationView(Long id, String vaccine, String batch, LocalDate appliedOn, LocalDate nextDueOn, String notes,
                                  boolean confirmed, String vetName, String clinicName, String recordedBy, boolean canAmend,
                                  long version, Instant updatedAt, boolean amended) {
    }

    public record DewormingView(Long id, String product, Deworming.Kind kind, LocalDate appliedOn, LocalDate nextDueOn,
                                String notes, boolean confirmed, String vetName, String clinicName, String recordedBy,
                                boolean canAmend, long version, boolean amended) {
    }

    public record ConsultationView(Long id, LocalDate visitDate, String reason, String observations, String diagnosis,
                                   BigDecimal weightKg, BigDecimal temperatureC, String vetName, String clinicName,
                                   boolean canAmend, long version, boolean amended) {
    }

    public record TreatmentView(Long id, Long consultationId, String description, String instructions, LocalDate startOn,
                                LocalDate endOn, LocalDate followUpOn, String vetName, String clinicName, boolean canAmend,
                                long version, boolean amended) {
    }

    public static String requireReason(String reason) {
        if (reason == null || reason.isBlank() || reason.trim().length() < 5) {
            throw utez.edu.mx.petcare.kernel.ApiException.badRequest(REASON_MSG + " (mínimo 5 caracteres)");
        }
        return reason.trim();
    }
}
