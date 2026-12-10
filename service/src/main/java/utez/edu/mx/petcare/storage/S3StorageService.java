package utez.edu.mx.petcare.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import utez.edu.mx.petcare.kernel.ApiException;

import java.util.UUID;

/**
 * Bucket S3 privado. Las credenciales salen de la cadena estándar de AWS (rol IAM de la instancia EC2);
 * nunca se escriben en el código. Los objetos se cifran en reposo (SSE-S3) y solo se entregan a través de la API,
 * que valida permisos antes de leerlos.
 */
@Service
@ConditionalOnProperty(name = "app.storage.type", havingValue = "s3")
public class S3StorageService implements StorageService {
    private final S3Client s3;
    private final String bucket;

    public S3StorageService(@Value("${app.storage.s3-bucket}") String bucket, @Value("${app.storage.s3-region}") String region) {
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("ENV_S3_BUCKET es obligatorio cuando ENV_STORAGE=s3");
        }
        this.bucket = bucket;
        this.s3 = S3Client.builder().region(Region.of(region)).build();
    }

    @Override
    public String save(byte[] content, String extension, String contentType) {
        String key = UUID.randomUUID() + "." + extension;
        s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType)
                .serverSideEncryption(ServerSideEncryption.AES256).build(), RequestBody.fromBytes(content));
        return key;
    }

    @Override
    public byte[] load(String key) {
        try {
            return s3.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(key).build()).asByteArray();
        } catch (NoSuchKeyException e) {
            throw ApiException.notFound("Archivo no encontrado");
        }
    }

    @Override
    public void delete(String key) {
        s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }
}
