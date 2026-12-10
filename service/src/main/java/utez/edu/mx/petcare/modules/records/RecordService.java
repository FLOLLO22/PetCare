package utez.edu.mx.petcare.modules.records;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import utez.edu.mx.petcare.audit.AuditService;
import utez.edu.mx.petcare.kernel.ApiException;
import utez.edu.mx.petcare.modules.care.Reminder;
import utez.edu.mx.petcare.modules.care.ReminderSync;
import utez.edu.mx.petcare.modules.clinics.ClinicRepository;
import utez.edu.mx.petcare.modules.records.RecordDtos.*;
import utez.edu.mx.petcare.modules.sharing.PetAccessService;
import utez.edu.mx.petcare.modules.sharing.PetAccessService.Access;
import utez.edu.mx.petcare.modules.sharing.Section;
import utez.edu.mx.petcare.modules.users.User;
import utez.edu.mx.petcare.modules.users.UserRepository;
import utez.edu.mx.petcare.security.CurrentUser;

import java.time.LocalDate;

import static utez.edu.mx.petcare.modules.records.RecordDtos.requireReason;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Carnet (vacunas y desparasitaciones) e historial médico (consultas y tratamientos).
 * - Los registros de veterinario quedan ligados al profesional y a la clínica del permiso usado.
 * - El propietario solo puede crear o corregir información "reportada por el propietario"; nunca diagnósticos.
 * - Toda corrección exige motivo, respeta la versión (409 si cambió) y deja el antes/después en la bitácora.
 */
@Service
@RequiredArgsConstructor
public class RecordService {
    private final VaccinationRepository vaccinations;
    private final DewormingRepository dewormings;
    private final ConsultationRepository consultations;
    private final TreatmentRepository treatments;
    private final PetAccessService access;
    private final UserRepository users;
    private final ClinicRepository clinics;
    private final CurrentUser currentUser;
    private final AuditService audit;
    private final ReminderSync reminders;

    // ---------------- Vacunas ----------------

    @Transactional
    public List<VaccinationView> vaccinations(Long petId) {
        access.read(petId, Section.VACCINES, null);
        Long uid = currentUser.id();
        return vaccinations.findByPetIdOrderByAppliedOnDescIdDesc(petId).stream().map(v -> vaccinationView(v, uid)).toList();
    }

    @Transactional
    public VaccinationView addVaccination(Long petId, VaccinationRequest req) {
        Access a = access.ownerOrVetWrite(petId, Section.VACCINES, req.clinicId());
        checkDates(req.appliedOn(), req.nextDueOn());
        Vaccination v = new Vaccination();
        initPreventive(v, a);
        applyVaccination(v, req);
        vaccinations.save(v);
        audit.record(a.actorId(), "VACCINATION_CREATED", "VACCINATION", v.getId(), petId, a.clinicId(), v.getVaccine());
        reminders.sync(a.pet(), Reminder.Type.VACCINE, "VACCINATION", v.getId(), v.getNextDueOn(), "Refuerzo de vacuna: " + v.getVaccine());
        return vaccinationView(v, a.actorId());
    }

    @Transactional
    public VaccinationView amendVaccination(Long id, VaccinationRequest req) {
        Vaccination v = vaccinations.findById(id).orElseThrow(() -> ApiException.notFound("Registro no encontrado"));
        Access a = authorizeAmend(v, Section.VACCINES);
        String reason = requireReason(req.amendReason());
        checkVersion(v.getVersion(), req.version());
        checkDates(req.appliedOn(), req.nextDueOn());
        Map<String, Object> before = vaccinationMap(v);
        applyVaccination(v, req);
        vaccinations.flush();
        audit.record(a.actorId(), "VACCINATION_AMENDED", "VACCINATION", id, v.getPet().getId(), a.clinicId(),
                AuditService.diff(before, vaccinationMap(v), reason));
        reminders.sync(v.getPet(), Reminder.Type.VACCINE, "VACCINATION", id, v.getNextDueOn(), "Refuerzo de vacuna: " + v.getVaccine());
        return vaccinationView(v, a.actorId());
    }

    // ---------------- Desparasitaciones ----------------

    @Transactional
    public List<DewormingView> dewormings(Long petId) {
        access.read(petId, Section.VACCINES, null);
        Long uid = currentUser.id();
        return dewormings.findByPetIdOrderByAppliedOnDescIdDesc(petId).stream().map(d -> dewormingView(d, uid)).toList();
    }

    @Transactional
    public DewormingView addDeworming(Long petId, DewormingRequest req) {
        Access a = access.ownerOrVetWrite(petId, Section.VACCINES, req.clinicId());
        checkDates(req.appliedOn(), req.nextDueOn());
        Deworming d = new Deworming();
        initPreventive(d, a);
        applyDeworming(d, req);
        dewormings.save(d);
        audit.record(a.actorId(), "DEWORMING_CREATED", "DEWORMING", d.getId(), petId, a.clinicId(), d.getProduct());
        reminders.sync(a.pet(), Reminder.Type.DEWORMING, "DEWORMING", d.getId(), d.getNextDueOn(), "Desparasitación: " + d.getProduct());
        return dewormingView(d, a.actorId());
    }

    @Transactional
    public DewormingView amendDeworming(Long id, DewormingRequest req) {
        Deworming d = dewormings.findById(id).orElseThrow(() -> ApiException.notFound("Registro no encontrado"));
        Access a = authorizeAmend(d, Section.VACCINES);
        String reason = requireReason(req.amendReason());
        checkVersion(d.getVersion(), req.version());
        checkDates(req.appliedOn(), req.nextDueOn());
        Map<String, Object> before = dewormingMap(d);
        applyDeworming(d, req);
        dewormings.flush();
        audit.record(a.actorId(), "DEWORMING_AMENDED", "DEWORMING", id, d.getPet().getId(), a.clinicId(),
                AuditService.diff(before, dewormingMap(d), reason));
        reminders.sync(d.getPet(), Reminder.Type.DEWORMING, "DEWORMING", id, d.getNextDueOn(), "Desparasitación: " + d.getProduct());
        return dewormingView(d, a.actorId());
    }

    // ---------------- Consultas ----------------

    @Transactional
    public List<ConsultationView> consultations(Long petId) {
        access.read(petId, Section.CONSULTATIONS, null);
        Long uid = currentUser.id();
        return consultations.findByPetIdOrderByVisitDateDescIdDesc(petId).stream().map(c -> consultationView(c, uid)).toList();
    }

    @Transactional
    public ConsultationView addConsultation(Long petId, ConsultationRequest req) {
        Access a = access.vetWrite(petId, Section.CONSULTATIONS, req.clinicId());
        Consultation c = new Consultation();
        c.setPet(a.pet());
        c.setVet(users.getReferenceById(a.actorId()));
        c.setClinic(clinics.getReferenceById(a.clinicId()));
        applyConsultation(c, req);
        consultations.save(c);
        audit.record(a.actorId(), "CONSULTATION_CREATED", "CONSULTATION", c.getId(), petId, a.clinicId(), c.getReason());
        return consultationView(c, a.actorId());
    }

    @Transactional
    public ConsultationView amendConsultation(Long id, ConsultationRequest req) {
        Consultation c = consultations.findById(id).orElseThrow(() -> ApiException.notFound("Registro no encontrado"));
        Access a = authorizeAmend(c, Section.CONSULTATIONS);
        String reason = requireReason(req.amendReason());
        checkVersion(c.getVersion(), req.version());
        Map<String, Object> before = consultationMap(c);
        applyConsultation(c, req);
        consultations.flush();
        audit.record(a.actorId(), "CONSULTATION_AMENDED", "CONSULTATION", id, c.getPet().getId(), a.clinicId(),
                AuditService.diff(before, consultationMap(c), reason));
        return consultationView(c, a.actorId());
    }

    // ---------------- Tratamientos ----------------

    @Transactional
    public List<TreatmentView> treatments(Long petId) {
        access.read(petId, Section.TREATMENTS, null);
        Long uid = currentUser.id();
        return treatments.findByPetIdOrderByStartOnDescIdDesc(petId).stream().map(t -> treatmentView(t, uid)).toList();
    }

    @Transactional
    public TreatmentView addTreatment(Long petId, TreatmentRequest req) {
        Access a = access.vetWrite(petId, Section.TREATMENTS, req.clinicId());
        Treatment t = new Treatment();
        t.setPet(a.pet());
        t.setVet(users.getReferenceById(a.actorId()));
        t.setClinic(clinics.getReferenceById(a.clinicId()));
        applyTreatment(t, req, petId);
        treatments.save(t);
        audit.record(a.actorId(), "TREATMENT_CREATED", "TREATMENT", t.getId(), petId, a.clinicId(), t.getDescription());
        reminders.sync(a.pet(), Reminder.Type.TREATMENT, "TREATMENT", t.getId(), t.getFollowUpOn(), "Seguimiento: " + t.getDescription());
        return treatmentView(t, a.actorId());
    }

    @Transactional
    public TreatmentView amendTreatment(Long id, TreatmentRequest req) {
        Treatment t = treatments.findById(id).orElseThrow(() -> ApiException.notFound("Registro no encontrado"));
        Access a = authorizeAmend(t, Section.TREATMENTS);
        String reason = requireReason(req.amendReason());
        checkVersion(t.getVersion(), req.version());
        Map<String, Object> before = treatmentMap(t);
        applyTreatment(t, req, t.getPet().getId());
        treatments.flush();
        audit.record(a.actorId(), "TREATMENT_AMENDED", "TREATMENT", id, t.getPet().getId(), a.clinicId(),
                AuditService.diff(before, treatmentMap(t), reason));
        reminders.sync(t.getPet(), Reminder.Type.TREATMENT, "TREATMENT", id, t.getFollowUpOn(), "Seguimiento: " + t.getDescription());
        return treatmentView(t, a.actorId());
    }

    // ---------------- Reglas comunes ----------------

    /**
     * Registro de veterinario: solo lo corrige el mismo profesional, con permiso de registro vigente en la misma clínica.
     * Registro del propietario: solo lo corrige el propietario.
     */
    private Access authorizeAmend(ClinicalRecord r, Section section) {
        Long uid = currentUser.id();
        Long petId = r.getPet().getId();
        if (r.getVet() == null) {
            Access a = access.owner(petId);
            return a;
        }
        if (!r.getVet().getId().equals(uid)) {
            access.read(petId, section, null); // 404 si no tiene ningún acceso
            throw ApiException.forbidden("Solo el profesional que creó el registro puede corregirlo");
        }
        return access.vetWrite(petId, section, r.getClinic().getId());
    }

    private void initPreventive(Preventive p, Access a) {
        p.setPet(a.pet());
        p.setRecordedBy(users.getReferenceById(a.actorId()));
        if (a.owner()) {
            p.setSource(Preventive.Source.OWNER);
        } else {
            p.setSource(Preventive.Source.VET);
            p.setVet(users.getReferenceById(a.actorId()));
            p.setClinic(clinics.getReferenceById(a.clinicId()));
        }
    }

    private static void checkVersion(long current, Long sent) {
        if (sent == null || sent != current) {
            throw ApiException.conflict("El registro cambió mientras lo editabas. Recarga y vuelve a intentar; no se sobrescribió nada.");
        }
    }

    private static void checkDates(LocalDate applied, LocalDate next) {
        if (next != null && next.isBefore(applied)) throw ApiException.badRequest("La próxima fecha no puede ser anterior a la aplicación");
    }

    private void applyVaccination(Vaccination v, VaccinationRequest r) {
        v.setVaccine(r.vaccine().trim());
        v.setBatch(blank(r.batch()));
        v.setAppliedOn(r.appliedOn());
        v.setNextDueOn(r.nextDueOn());
        v.setNotes(blank(r.notes()));
    }

    private void applyDeworming(Deworming d, DewormingRequest r) {
        d.setProduct(r.product().trim());
        d.setKind(r.kind());
        d.setAppliedOn(r.appliedOn());
        d.setNextDueOn(r.nextDueOn());
        d.setNotes(blank(r.notes()));
    }

    private void applyConsultation(Consultation c, ConsultationRequest r) {
        c.setVisitDate(r.visitDate());
        c.setReason(r.reason().trim());
        c.setObservations(blank(r.observations()));
        c.setDiagnosis(blank(r.diagnosis()));
        c.setWeightKg(r.weightKg());
        c.setTemperatureC(r.temperatureC());
    }

    private void applyTreatment(Treatment t, TreatmentRequest r, Long petId) {
        if (r.endOn() != null && r.endOn().isBefore(r.startOn())) throw ApiException.badRequest("La fecha de fin no puede ser anterior al inicio");
        if (r.consultationId() != null) {
            Consultation c = consultations.findById(r.consultationId()).filter(x -> x.getPet().getId().equals(petId))
                    .orElseThrow(() -> ApiException.badRequest("La consulta no pertenece a esta mascota"));
            t.setConsultation(c);
        } else {
            t.setConsultation(null);
        }
        t.setDescription(r.description().trim());
        t.setInstructions(blank(r.instructions()));
        t.setStartOn(r.startOn());
        t.setEndOn(r.endOn());
        t.setFollowUpOn(r.followUpOn());
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String name(User u) {
        return u == null ? null : u.getName();
    }

    private static String clinicName(ClinicalRecord r) {
        return r.getClinic() == null ? null : r.getClinic().getName();
    }

    private static boolean canAmend(ClinicalRecord r, Long uid, Preventive.Source source) {
        if (source == Preventive.Source.OWNER) return r.getPet().getOwner().getId().equals(uid);
        return r.getVet() != null && r.getVet().getId().equals(uid);
    }

    private VaccinationView vaccinationView(Vaccination v, Long uid) {
        return new VaccinationView(v.getId(), v.getVaccine(), v.getBatch(), v.getAppliedOn(), v.getNextDueOn(), v.getNotes(),
                v.getSource() == Preventive.Source.VET, name(v.getVet()), clinicName(v), name(v.getRecordedBy()),
                canAmend(v, uid, v.getSource()), v.getVersion(), v.getUpdatedAt(), v.getVersion() > 0);
    }

    private DewormingView dewormingView(Deworming d, Long uid) {
        return new DewormingView(d.getId(), d.getProduct(), d.getKind(), d.getAppliedOn(), d.getNextDueOn(), d.getNotes(),
                d.getSource() == Preventive.Source.VET, name(d.getVet()), clinicName(d), name(d.getRecordedBy()),
                canAmend(d, uid, d.getSource()), d.getVersion(), d.getVersion() > 0);
    }

    private ConsultationView consultationView(Consultation c, Long uid) {
        return new ConsultationView(c.getId(), c.getVisitDate(), c.getReason(), c.getObservations(), c.getDiagnosis(),
                c.getWeightKg(), c.getTemperatureC(), name(c.getVet()), clinicName(c), canAmend(c, uid, Preventive.Source.VET),
                c.getVersion(), c.getVersion() > 0);
    }

    private TreatmentView treatmentView(Treatment t, Long uid) {
        return new TreatmentView(t.getId(), t.getConsultation() == null ? null : t.getConsultation().getId(), t.getDescription(),
                t.getInstructions(), t.getStartOn(), t.getEndOn(), t.getFollowUpOn(), name(t.getVet()), clinicName(t),
                canAmend(t, uid, Preventive.Source.VET), t.getVersion(), t.getVersion() > 0);
    }

    private static Map<String, Object> vaccinationMap(Vaccination v) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("vacuna", v.getVaccine()); m.put("lote", v.getBatch()); m.put("aplicación", v.getAppliedOn());
        m.put("próxima", v.getNextDueOn()); m.put("notas", v.getNotes());
        return m;
    }

    private static Map<String, Object> dewormingMap(Deworming d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("producto", d.getProduct()); m.put("tipo", d.getKind()); m.put("aplicación", d.getAppliedOn());
        m.put("próxima", d.getNextDueOn()); m.put("notas", d.getNotes());
        return m;
    }

    private static Map<String, Object> consultationMap(Consultation c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fecha", c.getVisitDate()); m.put("motivo", c.getReason()); m.put("observaciones", c.getObservations());
        m.put("diagnóstico", c.getDiagnosis()); m.put("peso", c.getWeightKg()); m.put("temperatura", c.getTemperatureC());
        return m;
    }

    private static Map<String, Object> treatmentMap(Treatment t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("descripción", t.getDescription()); m.put("indicaciones", t.getInstructions()); m.put("inicio", t.getStartOn());
        m.put("fin", t.getEndOn()); m.put("seguimiento", t.getFollowUpOn());
        return m;
    }
}
