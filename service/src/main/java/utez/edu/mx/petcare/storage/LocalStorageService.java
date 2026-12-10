package utez.edu.mx.petcare.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import utez.edu.mx.petcare.kernel.ApiException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Guarda archivos en un directorio fuera de la imagen del contenedor (montado como volumen Docker).
 * Las claves son UUID aleatorios; no se usa nunca el nombre original del archivo.
 */
@Service
@ConditionalOnProperty(name = "app.storage.type", havingValue = "local", matchIfMissing = true)
public class LocalStorageService implements StorageService {
    private static final Pattern KEY = Pattern.compile("^[0-9a-f\\-]{36}\\.(jpg|png|pdf)$");
    private final Path root;

    public LocalStorageService(@Value("${app.storage.local-dir}") String dir) throws IOException {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    @Override
    public String save(byte[] content, String extension, String contentType) {
        String key = UUID.randomUUID() + "." + extension;
        try {
            Files.write(resolve(key), content);
            return key;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public byte[] load(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (IOException e) {
            throw ApiException.notFound("Archivo no encontrado");
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path resolve(String key) {
        if (!KEY.matcher(key).matches()) {
            throw ApiException.badRequest("Clave de archivo inválida");
        }
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) {
            throw ApiException.badRequest("Clave de archivo inválida");
        }
        return p;
    }
}
