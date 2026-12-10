package utez.edu.mx.petcare;

import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSupport.CleanDatabase.class)
public abstract class TestSupport {

    @TestConfiguration
    static class CleanDatabase {
        @Bean
        FlywayMigrationStrategy cleanMigrate() {
            return flyway -> {
                flyway.clean();
                flyway.migrate();
            };
        }
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JdbcTemplate jdbc;

    protected record Session(String token, long userId, String email) {
    }

    protected Session register(String name) throws Exception {
        String email = name.toLowerCase().replace(' ', '.') + "-" + UUID.randomUUID().toString().substring(0, 6) + "@test.mx";
        MvcResult r = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"%s\",\"email\":\"%s\",\"password\":\"secreto123\"}".formatted(name, email))).andReturn();
        return session(r, email);
    }

    protected Session login(String email, String password) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password))).andReturn();
        return session(r, email);
    }

    protected Session platformAdmin() throws Exception {
        return login("plataforma@test.mx", "Admin12345");
    }

    /** Crea clínica + veterinario verificado y miembro activo. Devuelve {clinicId} y la sesión del veterinario. */
    protected record VetSetup(long clinicId, Session vet) {
    }

    protected VetSetup clinicWithVet(String clinicName) throws Exception {
        Session admin = platformAdmin();
        long clinicId = id(mvc.perform(auth(post("/api/admin/clinics"), admin).content("{\"name\":\"%s\"}".formatted(clinicName))).andReturn());
        Session vet = register("Dra Vet");
        mvc.perform(auth(post("/api/profile/vet"), vet).content("{\"licenseNumber\":\"CED-%s\"}".formatted(UUID.randomUUID().toString().substring(0, 8))));
        mvc.perform(auth(post("/api/admin/vets/" + vet.userId() + "/review"), admin).content("{\"status\":\"VERIFIED\"}"));
        mvc.perform(auth(post("/api/clinics/" + clinicId + "/members"), admin).content("{\"email\":\"%s\",\"role\":\"VET\"}".formatted(vet.email())));
        return new VetSetup(clinicId, vet);
    }

    protected long createPet(Session owner, String name) throws Exception {
        return id(mvc.perform(auth(post("/api/pets"), owner)
                .content("{\"name\":\"%s\",\"species\":\"DOG\",\"sex\":\"MALE\",\"birthDate\":\"2022-03-01\"}".formatted(name))).andReturn());
    }

    protected long grant(Session owner, long petId, long clinicId, String sectionsJson, boolean write) throws Exception {
        return id(mvc.perform(auth(post("/api/pets/" + petId + "/grants"), owner)
                .content("{\"clinicId\":%d,\"sections\":%s,\"canWrite\":%s,\"days\":30}".formatted(clinicId, sectionsJson, write))).andReturn());
    }

    protected MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder b, Session s) {
        return b.header("Authorization", "Bearer " + s.token()).contentType(MediaType.APPLICATION_JSON);
    }

    protected static long id(MvcResult r) throws Exception {
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.data.id")).longValue();
    }

    private Session session(MvcResult r, String email) throws Exception {
        String json = r.getResponse().getContentAsString();
        return new Session(JsonPath.read(json, "$.data.accessToken"), ((Number) JsonPath.read(json, "$.data.user.id")).longValue(), email);
    }
}
