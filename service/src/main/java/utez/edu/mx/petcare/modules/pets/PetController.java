package utez.edu.mx.petcare.modules.pets;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import utez.edu.mx.petcare.kernel.ApiResponse;
import utez.edu.mx.petcare.modules.pets.PetDtos.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PetController {
    private final PetService service;

    public record StatusRequest(@NotNull Boolean active) {
    }

    @GetMapping("/pets")
    public ResponseEntity<ApiResponse<List<PetView>>> mine(@RequestParam(defaultValue = "false") boolean archived) {
        return ApiResponse.ok(service.mine(archived));
    }

    @GetMapping("/shared/pets")
    public ResponseEntity<ApiResponse<List<PetView>>> shared() {
        return ApiResponse.ok(service.shared());
    }

    @GetMapping("/pets/{id}")
    public ResponseEntity<ApiResponse<PetView>> get(@PathVariable Long id) {
        return ApiResponse.ok(service.get(id));
    }

    @PostMapping("/pets")
    public ResponseEntity<ApiResponse<PetView>> create(@Valid @RequestBody PetRequest req) {
        return ApiResponse.created(service.create(req));
    }

    @PutMapping("/pets/{id}")
    public ResponseEntity<ApiResponse<PetView>> update(@PathVariable Long id, @Valid @RequestBody PetRequest req) {
        return ApiResponse.ok(service.update(id, req));
    }

    @PatchMapping("/pets/{id}/status")
    public ResponseEntity<ApiResponse<PetView>> status(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        return ApiResponse.ok(service.setActive(id, req.active()));
    }

    @PostMapping(value = "/pets/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<PetView>> photo(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(service.uploadPhoto(id, file));
    }

    /** Datos médicos y fotos: nunca en caché compartida ni del Service Worker. */
    @GetMapping("/pets/{id}/photo")
    public ResponseEntity<byte[]> getPhoto(@PathVariable Long id) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(service.photo(id));
    }

    @GetMapping("/pets/{id}/weights")
    public ResponseEntity<ApiResponse<List<WeightView>>> weights(@PathVariable Long id) {
        return ApiResponse.ok(service.weights(id));
    }

    @PostMapping("/pets/{id}/weights")
    public ResponseEntity<ApiResponse<WeightView>> addWeight(@PathVariable Long id, @Valid @RequestBody WeightRequest req) {
        return ApiResponse.created(service.addWeight(id, req));
    }
}
