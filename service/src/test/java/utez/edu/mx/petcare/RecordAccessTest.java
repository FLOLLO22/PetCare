package utez.edu.mx.petcare;

import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Pruebas de permisos y acceso a expedientes (criterio de aceptación 14). */
class RecordAccessTest extends TestSupport {

    private static final String CONSULTATION = """
            {"visitDate":"2026-11-20","reason":"Revisión general","diagnosis":"Sano","weightKg":12.5,"temperatureC":38.5}""";

    @Test
    void propietarioAdministraVariasMascotasYNadieMasLasVe() throws Exception {
        Session owner = register("Laura Pérez");
        long rocky = createPet(owner, "Rocky");
        createPet(owner, "Luna");
        mvc.perform(auth(get("/api/pets"), owner)).andExpect(jsonPath("$.data.length()").value(2));

        Session stranger = register("Extraño");
        mvc.perform(auth(get("/api/pets/" + rocky), stranger)).andExpect(status().isNotFound());
        mvc.perform(auth(get("/api/pets/" + rocky + "/vaccinations"), stranger)).andExpect(status().isNotFound());
        // El administrador de plataforma tampoco ve expedientes por su rol.
        mvc.perform(auth(get("/api/pets/" + rocky + "/consultations"), platformAdmin())).andExpect(status().isNotFound());
    }

    @Test
    void propietarioReportaVacunasPeroNoPuedeRegistrarConsultas() throws Exception {
        Session owner = register("Mario");
        long pet = createPet(owner, "Toby");
        mvc.perform(auth(post("/api/pets/" + pet + "/vaccinations"), owner)
                        .content("{\"vaccine\":\"Rabia\",\"appliedOn\":\"2026-01-10\",\"nextDueOn\":\"2027-01-10\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.confirmed").value(false))
                .andExpect(jsonPath("$.data.vetName").doesNotExist());
        mvc.perform(auth(post("/api/pets/" + pet + "/consultations"), owner).content(CONSULTATION)).andExpect(status().isNotFound());
        // Se generó el recordatorio del refuerzo.
        mvc.perform(auth(get("/api/reminders"), owner)).andExpect(jsonPath("$.data[0].type").value("VACCINE"));
    }

    @Test
    void veterinarioSoloAccedeConPermisoYDentroDelAlcance() throws Exception {
        Session owner = register("Ana");
        long pet = createPet(owner, "Max");
        VetSetup clinic = clinicWithVet("Clínica Norte");
        Session vet = clinic.vet();

        mvc.perform(auth(get("/api/pets/" + pet), vet)).andExpect(status().isNotFound());

        long grantId = grant(owner, pet, clinic.clinicId(), "[\"VACCINES\",\"CONSULTATIONS\"]", false);
        mvc.perform(auth(get("/api/shared/pets"), vet)).andExpect(jsonPath("$.data[*].id", hasItem((int) pet)));
        mvc.perform(auth(get("/api/pets/" + pet + "/vaccinations"), vet)).andExpect(status().isOk());
        // Solo lectura: no puede registrar.
        mvc.perform(auth(post("/api/pets/" + pet + "/consultations"), vet).content(CONSULTATION)).andExpect(status().isForbidden());
        // Sección no compartida.
        mvc.perform(auth(get("/api/pets/" + pet + "/documents"), vet)).andExpect(status().isForbidden());

        mvc.perform(auth(post("/api/grants/" + grantId + "/revoke"), owner)).andExpect(jsonPath("$.data.active").value(false));
        grant(owner, pet, clinic.clinicId(), "[\"VACCINES\",\"CONSULTATIONS\"]", true);
        mvc.perform(auth(post("/api/pets/" + pet + "/consultations"), vet).content(CONSULTATION))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.vetName").value("Dra Vet"))
                .andExpect(jsonPath("$.data.clinicName").value("Clínica Norte"));
        mvc.perform(auth(post("/api/pets/" + pet + "/vaccinations"), vet)
                        .content("{\"vaccine\":\"Parvovirus\",\"appliedOn\":\"2026-11-20\"}"))
                .andExpect(jsonPath("$.data.confirmed").value(true));
        mvc.perform(auth(post("/api/pets/" + pet + "/treatments"), vet)
                .content("{\"description\":\"Antibiótico\",\"startOn\":\"2026-11-20\"}")).andExpect(status().isForbidden());

        // El propietario ve el registro e identifica al profesional; la consulta quedó en su actividad.
        mvc.perform(auth(get("/api/pets/" + pet + "/consultations"), owner)).andExpect(jsonPath("$.data[0].vetName").value("Dra Vet"));
        mvc.perform(auth(get("/api/pets/" + pet + "/activity"), owner))
                .andExpect(jsonPath("$.data.items[*].action", hasItems("CONSULTATION_CREATED", "RECORD_VIEWED", "ACCESS_GRANTED", "ACCESS_REVOKED")));
    }

    @Test
    void permisoRevocadoOVencidoCortaElAcceso() throws Exception {
        Session owner = register("Eva");
        long pet = createPet(owner, "Kira");
        VetSetup c = clinicWithVet("Clínica Sur");
        long g = grant(owner, pet, c.clinicId(), "[\"VACCINES\"]", false);
        mvc.perform(auth(get("/api/pets/" + pet + "/vaccinations"), c.vet())).andExpect(status().isOk());
        jdbc.update("update access_grants set expires_at = date_sub(utc_timestamp(6), interval 1 minute) where id = ?", g);
        mvc.perform(auth(get("/api/pets/" + pet + "/vaccinations"), c.vet())).andExpect(status().isNotFound());

        long g2 = grant(owner, pet, c.clinicId(), "[\"VACCINES\"]", false);
        mvc.perform(auth(get("/api/pets/" + pet + "/vaccinations"), c.vet())).andExpect(status().isOk());
        mvc.perform(auth(post("/api/grants/" + g2 + "/revoke"), c.vet())).andExpect(status().isNotFound());
        mvc.perform(auth(post("/api/grants/" + g2 + "/revoke"), owner)).andExpect(status().isOk());
        mvc.perform(auth(get("/api/pets/" + pet + "/vaccinations"), c.vet())).andExpect(status().isNotFound());
    }

    @Test
    void veterinarioDesactivadoOSinCedulaVerificadaNoAccede() throws Exception {
        Session owner = register("Iván");
        long pet = createPet(owner, "Nala");
        VetSetup c = clinicWithVet("Clínica Este");
        grant(owner, pet, c.clinicId(), "[\"VACCINES\"]", false);
        Session admin = platformAdmin();
        mvc.perform(auth(post("/api/admin/vets/" + c.vet().userId() + "/review"), admin).content("{\"status\":\"REJECTED\"}"));
        mvc.perform(auth(get("/api/pets/" + pet + "/vaccinations"), c.vet())).andExpect(status().isNotFound());
    }

    @Test
    void correccionesAuditadasSoloPorElAutorYSinSobrescribirEnSilencio() throws Exception {
        Session owner = register("Sofía");
        long pet = createPet(owner, "Bruno");
        VetSetup c = clinicWithVet("Clínica Centro");
        grant(owner, pet, c.clinicId(), "[\"CONSULTATIONS\"]", true);
        long cons = id(mvc.perform(auth(post("/api/pets/" + pet + "/consultations"), c.vet()).content(CONSULTATION)).andReturn());

        String amend = """
                {"visitDate":"2026-11-20","reason":"Revisión general","diagnosis":"Otitis leve","amendReason":"%s","version":%d}""";
        // El propietario no puede editar diagnósticos.
        mvc.perform(auth(put("/api/consultations/" + cons), owner).content(amend.formatted("Cambio indebido", 0))).andExpect(status().isForbidden());
        // Sin motivo no se acepta.
        mvc.perform(auth(put("/api/consultations/" + cons), c.vet()).content(amend.formatted("", 0))).andExpect(status().isBadRequest());
        mvc.perform(auth(put("/api/consultations/" + cons), c.vet()).content(amend.formatted("Resultado de laboratorio", 0)))
                .andExpect(jsonPath("$.data.diagnosis").value("Otitis leve"))
                .andExpect(jsonPath("$.data.amended").value(true));
        // Versión vieja: conflicto, no sobrescribe.
        mvc.perform(auth(put("/api/consultations/" + cons), c.vet()).content(amend.formatted("Otro cambio", 0))).andExpect(status().isConflict());
        // Otro veterinario de otra clínica con permiso tampoco puede corregirlo.
        VetSetup other = clinicWithVet("Clínica Oeste");
        grant(owner, pet, other.clinicId(), "[\"CONSULTATIONS\"]", true);
        mvc.perform(auth(put("/api/consultations/" + cons), other.vet()).content(amend.formatted("Intento ajeno", 1))).andExpect(status().isForbidden());

        mvc.perform(auth(get("/api/pets/" + pet + "/activity"), owner))
                .andExpect(jsonPath("$.data.items[?(@.action=='CONSULTATION_AMENDED')].details", hasItem(allOf(
                        containsString("Resultado de laboratorio"), containsString("\"Sano\" → \"Otitis leve\"")))));
    }

    @Test
    void edicionConcurrenteDeLaFichaDevuelveConflicto() throws Exception {
        Session owner = register("Pablo");
        long pet = createPet(owner, "Coco");
        String body = "{\"name\":\"%s\",\"species\":\"DOG\",\"sex\":\"MALE\",\"version\":0}";
        mvc.perform(auth(put("/api/pets/" + pet), owner).content(body.formatted("Coco 1"))).andExpect(status().isOk());
        mvc.perform(auth(put("/api/pets/" + pet), owner).content(body.formatted("Coco 2"))).andExpect(status().isConflict());
        mvc.perform(auth(get("/api/pets/" + pet), owner)).andExpect(jsonPath("$.data.name").value("Coco 1"));
    }
}
