package utez.edu.mx.petcare;

import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import utez.edu.mx.petcare.modules.push.PushService;
import utez.edu.mx.petcare.modules.push.VapidKeys;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DocumentsTagsPushTest extends TestSupport {

    private static final byte[] PDF = "%PDF-1.4\n1 0 obj << /Type /Catalog >> endobj\ntrailer << /Root 1 0 R >>\n%%EOF".getBytes(StandardCharsets.ISO_8859_1);

    @Test
    void documentosSoloParaAutorizadosYConValidacionDeContenido() throws Exception {
        Session owner = register("Rosa");
        long pet = createPet(owner, "Pelusa");
        var res = mvc.perform(multipart("/api/pets/" + pet + "/documents")
                        .file(new MockMultipartFile("file", "receta.pdf", "application/pdf", PDF))
                        .param("type", "PRESCRIPTION").param("title", "Receta noviembre")
                        .header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isCreated()).andReturn();
        long doc = id(res);

        mvc.perform(multipart("/api/pets/" + pet + "/documents")
                        .file(new MockMultipartFile("file", "x.pdf", "application/pdf", "<html>no</html>".getBytes()))
                        .param("type", "OTHER").param("title", "Falso").header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/pets/" + pet + "/documents")
                        .file(new MockMultipartFile("file", "x.pdf", "application/pdf", "%PDF-1.4 /OpenAction << /JS (app.alert(1)) >>".getBytes()))
                        .param("type", "OTHER").param("title", "Activo").header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isBadRequest());

        Session stranger = register("Otro");
        mvc.perform(get("/api/documents/" + doc + "/download").header("Authorization", "Bearer " + stranger.token())).andExpect(status().isNotFound());
        mvc.perform(get("/api/documents/" + doc + "/download")).andExpect(status().isUnauthorized());

        VetSetup c = clinicWithVet("Clínica Docs");
        grant(owner, pet, c.clinicId(), "[\"VACCINES\"]", false);
        mvc.perform(get("/api/documents/" + doc + "/download").header("Authorization", "Bearer " + c.vet().token())).andExpect(status().isForbidden());
        grant(owner, pet, c.clinicId(), "[\"DOCUMENTS\"]", false);
        mvc.perform(get("/api/documents/" + doc + "/download").header("Authorization", "Bearer " + c.vet().token()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        // El veterinario no puede borrar un documento que no subió.
        mvc.perform(delete("/api/documents/" + doc).header("Authorization", "Bearer " + c.vet().token())).andExpect(status().isForbidden());
        mvc.perform(auth(get("/api/pets/" + pet + "/activity"), owner)).andExpect(jsonPath("$.data.items[*].action", hasItem("DOCUMENT_DOWNLOADED")));
    }

    @Test
    void subidasIncompletasResponden400ConMensajeClaro() throws Exception {
        Session owner = register("Inés");
        long pet = createPet(owner, "Toby");
        // Sin el tipo de documento.
        mvc.perform(multipart("/api/pets/" + pet + "/documents")
                        .file(new MockMultipartFile("file", "x.pdf", "application/pdf", PDF))
                        .param("title", "Sin tipo").header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Falta un dato obligatorio en la solicitud"));
        // Con el título vacío.
        mvc.perform(multipart("/api/pets/" + pet + "/documents")
                        .file(new MockMultipartFile("file", "x.pdf", "application/pdf", PDF))
                        .param("type", "OTHER").param("title", "").header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El título es obligatorio (máximo 150 caracteres)"));
        // Sin archivo, tanto en documentos como en la foto de la mascota.
        mvc.perform(multipart("/api/pets/" + pet + "/documents")
                        .param("type", "OTHER").param("title", "Sin archivo").header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Falta un dato obligatorio en la solicitud"));
        mvc.perform(multipart("/api/pets/" + pet + "/photo").header("Authorization", "Bearer " + owner.token()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void elQrMuestraSoloDatosMinimosYSePuedeRevocar() throws Exception {
        Session owner = register("Hugo");
        long pet = createPet(owner, "Firulais");
        mvc.perform(auth(post("/api/pets/" + pet + "/vaccinations"), owner).content("{\"vaccine\":\"Rabia\",\"appliedOn\":\"2026-01-10\"}"));
        var r = mvc.perform(auth(put("/api/pets/" + pet + "/tag"), owner)
                        .content("{\"showPhoto\":false,\"showSpecies\":true,\"emergencyMessage\":\"Soy diabético, llama a mi familia\",\"contactPhone\":\"7771234567\"}"))
                .andExpect(status().isOk()).andReturn();
        String url = com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.data.url");
        String token = url.substring(url.lastIndexOf('/') + 1);
        assertEquals(22, token.length());

        mvc.perform(get("/api/public/tags/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Firulais"))
                .andExpect(jsonPath("$.data.contactPhone").value("7771234567"))
                .andExpect(content().string(not(containsString("Rabia"))))
                .andExpect(content().string(not(containsString(owner.email()))));

        var r2 = mvc.perform(auth(put("/api/pets/" + pet + "/tag?regenerate=true"), owner).content("{\"showPhoto\":false,\"showSpecies\":false}")).andReturn();
        String url2 = com.jayway.jsonpath.JsonPath.read(r2.getResponse().getContentAsString(), "$.data.url");
        assertNotEquals(url, url2);
        mvc.perform(get("/api/public/tags/" + token)).andExpect(status().isNotFound());
        mvc.perform(auth(delete("/api/pets/" + pet + "/tag"), owner)).andExpect(status().isOk());
        mvc.perform(get("/api/public/tags/" + url2.substring(url2.lastIndexOf('/') + 1))).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/tags/../../etc")).andExpect(status().is4xxClientError());
        mvc.perform(get("/api/public/tags/AAAAAAAAAAAAAAAAAAAAAA")).andExpect(status().isNotFound());
    }

    @Test
    void firmaVapidValidaConLaClavePublica() throws Exception {
        String[] keys = VapidKeys.generate();
        PushService push = new PushService(keys[0], keys[1], "mailto:test@test.mx");
        assertTrue(push.enabled());
        String jwt = push.vapidJwt("https://fcm.googleapis.com/fcm/send/abc123");
        SignedJWT parsed = SignedJWT.parse(jwt);
        assertTrue(parsed.verify(new ECDSAVerifier(VapidKeys.publicKey(keys[0]))));
        assertEquals("https://fcm.googleapis.com", parsed.getJWTClaimsSet().getAudience().getFirst());
        assertFalse(new PushService("", "", "mailto:x@x.mx").enabled());
    }

    @Test
    void sinClavesVapidLaSuscripcionSeRechazaConMensajeClaro() throws Exception {
        Session owner = register("Lía");
        mvc.perform(get("/api/push/public-key")).andExpect(jsonPath("$.data.enabled").value(false));
        mvc.perform(auth(post("/api/push/subscriptions"), owner)
                .content("{\"endpoint\":\"https://example.com/x\",\"p256dh\":\"a\",\"auth\":\"b\"}")).andExpect(status().isServiceUnavailable());
    }
}
