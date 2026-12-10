package utez.edu.mx.petcare;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import utez.edu.mx.petcare.modules.push.VapidKeys;

import java.util.Arrays;

@SpringBootApplication
@EnableScheduling
public class PetcareApplication {
    public static void main(String[] args) throws Exception {
        if (Arrays.asList(args).contains("--generate-vapid-keys")) {
            VapidKeys.printNewKeyPair();
            return;
        }
        SpringApplication.run(PetcareApplication.class, args);
    }
}
