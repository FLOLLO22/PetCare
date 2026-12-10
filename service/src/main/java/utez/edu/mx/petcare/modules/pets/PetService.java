package utez.edu.mx.petcare.modules.pets;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import utez.edu.mx.petcare.audit.AuditService;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.modules.clinics.ClinicRepository;
import utez.edu.mx.petcare.modules.clinics.ClinicMembershipRepository;
import utez.edu.mx.petcare.modules.pets.PetDtos.*;
import utez.edu.mx.petcare.modules.sharing.PetAccessService;
import utez.edu.mx.petcare.modules.sharing.PetAccessService.Access;
import utez.edu.mx.petcare.modules.users.UserRepository;
import utez.edu.mx.petcare.security.CurrentUser;
import utez.edu.mx.petcare.storage.FileValidator;
import utez.edu.mx.petcare.storage.ImageProcessor;
import utez.edu.mx.petcare.storage.StorageService;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PetService {
    private final PetRepository pets;
    private final WeightRecordRepository weights;
    private final UserRepository users;
    private final ClinicRepository clinics;
    private final ClinicMembershipRepository memberships;
    private final PetAccessService access;
    private final CurrentUser currentUser;
    private final FileValidator files;
    private final StorageService storage;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<PetView> mine(boolean archived) {
        return pets.findByOwnerIdAndActiveOrderByNameAsc(currentUser.id(), !archived).stream().map(p -> view(p, true)).toList();
    }

    /** Mascotas que el veterinario puede consultar gracias a permisos vigentes de sus clínicas. */
    @Transactional(readOnly = true)
    public List<PetView> shared() {
        List<Long> clinicIds = memberships.activeVetClinicIds(currentUser.id());
        if (clinicIds.isEmpty()) return List.of();
        return pets.sharedWithClinics(clinicIds, Instant.now()).stream().map(p -> view(p, false)).toList();
    }

    @Transactional
    public PetView get(Long id) {
        Access a = access.read(id, null, null);
        return view(a.pet(), a.owner());
    }

    @Transactional
    public PetView create(PetRequest req) {
        Pet p = new Pet();
        p.setOwner(users.getReferenceById(currentUser.id()));
        apply(p, req);
        pets.save(p);
        return view(p, true);
    }

    /** Usa bloqueo optimista: si otro dispositivo modificó la ficha, responde 409 en lugar de sobrescribir. */
    @Transactional
    public PetView update(Long id, PetRequest req) {
        Pet p = access.owner(id).pet();
        if (req.version() == null || req.version() != p.getVersion()) {
            throw ApiException.conflict("La ficha cambió desde otro dispositivo. Recarga para ver la versión actual.");
        }
        apply(p, req);
        pets.flush();
        return view(p, true);
    }

    @Transactional
    public PetView setActive(Long id, boolean active) {
        Pet p = access.owner(id).pet();
        p.setActive(active);
        return view(p, true);
    }

    @Transactional
    public PetView uploadPhoto(Long id, MultipartFile file) {
        Pet p = access.owner(id).pet();
        ImageProcessor.Processed img = files.validateImage(file);
        String old = p.getPhotoKey();
        p.setPhotoKey(storage.save(img.bytes(), "jpg", "image/jpeg"));
        pets.flush();
        if (old != null) storage.delete(old);
        return view(p, true);
    }

    @Transactional
    public byte[] photo(Long id) {
        Pet p = access.read(id, null, null).pet();
        if (p.getPhotoKey() == null) throw ApiException.notFound("La mascota no tiene fotografía");
        return storage.load(p.getPhotoKey());
    }

    @Transactional
    public List<WeightView> weights(Long petId) {
        access.read(petId, null, null);
        return weights.findTop50ByPetIdOrderByMeasuredOnDescIdDesc(petId).stream().map(w -> new WeightView(w.getId(), w.getWeightKg(),
                w.getMeasuredOn(), w.getSource(), w.getRecordedBy().getName(), w.getClinic() == null ? null : w.getClinic().getName())).toList();
    }

    @Transactional
    public WeightView addWeight(Long petId, WeightRequest req) {
        Access a = access.ownerOrVetWrite(petId, utez.edu.mx.petcare.modules.sharing.Section.CONSULTATIONS, req.clinicId());
        WeightRecord w = new WeightRecord();
        w.setPet(a.pet());
        w.setWeightKg(req.weightKg());
        w.setMeasuredOn(req.measuredOn());
        w.setSource(a.owner() ? "OWNER" : "VET");
        w.setRecordedBy(users.getReferenceById(a.actorId()));
        if (a.professional()) w.setClinic(clinics.getReferenceById(a.clinicId()));
        weights.save(w);
        if (a.professional()) audit.record(a.actorId(), "WEIGHT_RECORDED", "WEIGHT", w.getId(), petId, a.clinicId(), req.weightKg() + " kg");
        var u = users.findById(a.actorId()).orElseThrow();
        return new WeightView(w.getId(), w.getWeightKg(), w.getMeasuredOn(), w.getSource(), u.getName(),
                w.getClinic() == null ? null : clinics.findById(a.clinicId()).map(c -> c.getName()).orElse(null));
    }

    private void apply(Pet p, PetRequest req) {
        p.setName(req.name().trim());
        p.setSpecies(req.species());
        p.setBreed(blank(req.breed()));
        p.setBirthDate(req.birthDate());
        p.setBirthDateEstimated(req.birthDate() != null && Boolean.TRUE.equals(req.birthDateEstimated()));
        p.setSex(req.sex());
        p.setColor(blank(req.color()));
        p.setDistinguishingMarks(blank(req.distinguishingMarks()));
        p.setMicrochip(blank(req.microchip()));
    }

    private static String blank(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private PetView view(Pet p, boolean mine) {
        var w = weights.findFirstByPetIdOrderByMeasuredOnDescIdDesc(p.getId()).orElse(null);
        return new PetView(p.getId(), p.getName(), p.getSpecies(), p.getBreed(), p.getBirthDate(), p.isBirthDateEstimated(),
                p.getSex(), p.getColor(), p.getDistinguishingMarks(), p.getMicrochip(), p.getPhotoKey() != null, p.isActive(),
                w == null ? null : w.getWeightKg(), w == null ? null : w.getMeasuredOn(), mine,
                mine ? null : p.getOwner().getName(), mine ? null : p.getOwner().getPhone(), p.getVersion(), p.getUpdatedAt());
    }
}
