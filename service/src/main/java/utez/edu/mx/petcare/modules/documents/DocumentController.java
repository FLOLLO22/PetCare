package utez.edu.mx.petcare.modules.documents;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import utez.edu.mx.petcare.audit.AuditService;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.kernel.ApiResponse;
import utez.edu.mx.petcare.modules.clinics.ClinicRepository;
import utez.edu.mx.petcare.modules.sharing.PetAccessService;
import utez.edu.mx.petcare.modules.sharing.PetAccessService.Access;
import utez.edu.mx.petcare.modules.sharing.Section;
import utez.edu.mx.petcare.modules.users.UserRepository;
import utez.edu.mx.petcare.security.CurrentUser;
import utez.edu.mx.petcare.security.Tokens;
import utez.edu.mx.petcare.storage.FileValidator;
import utez.edu.mx.petcare.storage.StorageService;

import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

/**
 * Documentos (recetas, certificados, resultados). Se guardan en S3/almacenamiento privado y solo se descargan
 * a través de la API tras validar permisos. Cada descarga de un profesional queda en la bitácora.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DocumentController {

    private static final String TITLE_MSG = "El título es obligatorio (máximo 150 caracteres)";

    private final PetDocumentRepository documents;
    private final PetAccessService access;
    private final FileValidator files;
    private final StorageService storage;
    private final UserRepository users;
    private final ClinicRepository clinics;
    private final CurrentUser currentUser;
    private final AuditService audit;

    public record DocumentView(Long id, PetDocument.Type type, String title, String contentType, int sizeBytes,
                               String uploadedBy, String clinicName, boolean canDelete, Instant createdAt) {
    }

    @GetMapping("/pets/{petId}/documents")
    @Transactional
    public ResponseEntity<ApiResponse<List<DocumentView>>> list(@PathVariable Long petId) {
        access.read(petId, Section.DOCUMENTS, null);
        Long uid = currentUser.id();
        return ApiResponse.ok(documents.findByPetIdAndDeletedAtIsNullOrderByCreatedAtDesc(petId).stream().map(d -> view(d, uid)).toList());
    }

    @PostMapping(value = "/pets/{petId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public ResponseEntity<ApiResponse<DocumentView>> upload(@PathVariable Long petId,
                                                            @RequestParam("file") MultipartFile file,
                                                            @RequestParam("type") PetDocument.Type type,
                                                            @RequestParam("title") @NotBlank(message = TITLE_MSG) @Size(max = 150, message = TITLE_MSG) String title,
                                                            @RequestParam(value = "clinicId", required = false) Long clinicId) {
        if (title == null || title.isBlank() || title.length() > 150) throw ApiException.badRequest(TITLE_MSG);
        Access a = access.ownerOrVetWrite(petId, Section.DOCUMENTS, clinicId);
        FileValidator.Validated v = files.validateDocument(file);
        PetDocument d = new PetDocument();
        d.setPet(a.pet());
        d.setUploadedBy(users.getReferenceById(a.actorId()));
        if (a.professional()) d.setClinic(clinics.getReferenceById(a.clinicId()));
        d.setType(type);
        d.setTitle(title.trim());
        d.setContentType(v.contentType());
        d.setSizeBytes(v.bytes().length);
        d.setSha256(sha256(v.bytes()));
        d.setStorageKey(storage.save(v.bytes(), v.extension(), v.contentType()));
        documents.save(d);
        audit.record(a.actorId(), "DOCUMENT_UPLOADED", "DOCUMENT", d.getId(), petId, a.clinicId(), d.getTitle());
        return ApiResponse.created(view(d, a.actorId()));
    }

    @GetMapping("/documents/{id}/download")
    @Transactional
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        PetDocument d = documents.findById(id).filter(x -> x.getDeletedAt() == null)
                .orElseThrow(() -> ApiException.notFound("Documento no encontrado"));
        Access a = access.read(d.getPet().getId(), Section.DOCUMENTS, null);
        if (a.professional()) {
            audit.record(a.actorId(), "DOCUMENT_DOWNLOADED", "DOCUMENT", id, d.getPet().getId(), a.clinicId(), d.getTitle());
        }
        String ext = d.getContentType().equals("application/pdf") ? ".pdf" : ".jpg";
        String filename = d.getTitle().replaceAll("[^A-Za-z0-9._ -]", "_") + ext;
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(d.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox; default-src 'none'")
                .cacheControl(CacheControl.noStore())
                .body(storage.load(d.getStorageKey()));
    }

    /** Solo quien subió el documento puede retirarlo; se conserva el registro (borrado lógico) por trazabilidad. */
    @DeleteMapping("/documents/{id}")
    @Transactional
    public ResponseEntity<ApiResponse<Object>> delete(@PathVariable Long id) {
        PetDocument d = documents.findById(id).filter(x -> x.getDeletedAt() == null)
                .orElseThrow(() -> ApiException.notFound("Documento no encontrado"));
        Access a = access.read(d.getPet().getId(), Section.DOCUMENTS, null);
        if (!d.getUploadedBy().getId().equals(a.actorId())) {
            throw ApiException.forbidden("Solo quien subió el documento puede eliminarlo");
        }
        d.setDeletedAt(Instant.now());
        audit.record(a.actorId(), "DOCUMENT_DELETED", "DOCUMENT", id, d.getPet().getId(), a.clinicId(), d.getTitle());
        return ApiResponse.ok(null);
    }

    private DocumentView view(PetDocument d, Long uid) {
        return new DocumentView(d.getId(), d.getType(), d.getTitle(), d.getContentType(), d.getSizeBytes(),
                d.getUploadedBy().getName(), d.getClinic() == null ? null : d.getClinic().getName(),
                d.getUploadedBy().getId().equals(uid), d.getCreatedAt());
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
