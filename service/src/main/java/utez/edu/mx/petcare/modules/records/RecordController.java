package utez.edu.mx.petcare.modules.records;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import utez.edu.mx.petcare.kernel.ApiResponse;
import utez.edu.mx.petcare.modules.records.RecordDtos.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RecordController {
    private final RecordService service;

    @GetMapping("/pets/{petId}/vaccinations")
    public ResponseEntity<ApiResponse<List<VaccinationView>>> vaccinations(@PathVariable Long petId) {
        return ApiResponse.ok(service.vaccinations(petId));
    }

    @PostMapping("/pets/{petId}/vaccinations")
    public ResponseEntity<ApiResponse<VaccinationView>> addVaccination(@PathVariable Long petId, @Valid @RequestBody VaccinationRequest req) {
        return ApiResponse.created(service.addVaccination(petId, req));
    }

    @PutMapping("/vaccinations/{id}")
    public ResponseEntity<ApiResponse<VaccinationView>> amendVaccination(@PathVariable Long id, @Valid @RequestBody VaccinationRequest req) {
        return ApiResponse.ok(service.amendVaccination(id, req));
    }

    @GetMapping("/pets/{petId}/dewormings")
    public ResponseEntity<ApiResponse<List<DewormingView>>> dewormings(@PathVariable Long petId) {
        return ApiResponse.ok(service.dewormings(petId));
    }

    @PostMapping("/pets/{petId}/dewormings")
    public ResponseEntity<ApiResponse<DewormingView>> addDeworming(@PathVariable Long petId, @Valid @RequestBody DewormingRequest req) {
        return ApiResponse.created(service.addDeworming(petId, req));
    }

    @PutMapping("/dewormings/{id}")
    public ResponseEntity<ApiResponse<DewormingView>> amendDeworming(@PathVariable Long id, @Valid @RequestBody DewormingRequest req) {
        return ApiResponse.ok(service.amendDeworming(id, req));
    }

    @GetMapping("/pets/{petId}/consultations")
    public ResponseEntity<ApiResponse<List<ConsultationView>>> consultations(@PathVariable Long petId) {
        return ApiResponse.ok(service.consultations(petId));
    }

    @PostMapping("/pets/{petId}/consultations")
    public ResponseEntity<ApiResponse<ConsultationView>> addConsultation(@PathVariable Long petId, @Valid @RequestBody ConsultationRequest req) {
        return ApiResponse.created(service.addConsultation(petId, req));
    }

    @PutMapping("/consultations/{id}")
    public ResponseEntity<ApiResponse<ConsultationView>> amendConsultation(@PathVariable Long id, @Valid @RequestBody ConsultationRequest req) {
        return ApiResponse.ok(service.amendConsultation(id, req));
    }

    @GetMapping("/pets/{petId}/treatments")
    public ResponseEntity<ApiResponse<List<TreatmentView>>> treatments(@PathVariable Long petId) {
        return ApiResponse.ok(service.treatments(petId));
    }

    @PostMapping("/pets/{petId}/treatments")
    public ResponseEntity<ApiResponse<TreatmentView>> addTreatment(@PathVariable Long petId, @Valid @RequestBody TreatmentRequest req) {
        return ApiResponse.created(service.addTreatment(petId, req));
    }

    @PutMapping("/treatments/{id}")
    public ResponseEntity<ApiResponse<TreatmentView>> amendTreatment(@PathVariable Long id, @Valid @RequestBody TreatmentRequest req) {
        return ApiResponse.ok(service.amendTreatment(id, req));
    }
}
