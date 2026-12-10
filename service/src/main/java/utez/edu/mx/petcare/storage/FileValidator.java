package utez.edu.mx.petcare.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import utez.edu.mx.petcare.kernel.ApiException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Valida documentos por contenido real (firma binaria), no por extensión ni por el Content-Type del navegador.
 * - JPG/PNG: se re-codifican (sin metadatos).
 * - PDF: se acepta si empieza con %PDF- y no contiene JavaScript embebido ni acciones de apertura automáticas.
 */
@Component
@RequiredArgsConstructor
public class FileValidator {
    public static final long MAX_BYTES = 10L * 1024 * 1024;
    private final ImageProcessor images;

    public record Validated(byte[] bytes, String extension, String contentType) {
    }

    public Validated validateDocument(MultipartFile file) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("Selecciona un archivo");
        if (file.getSize() > MAX_BYTES) throw ApiException.badRequest("El archivo supera los 10 MB");
        byte[] b;
        try {
            b = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("No se pudo leer el archivo");
        }
        if (ImageProcessor.isJpeg(b) || ImageProcessor.isPng(b)) {
            return new Validated(images.process(file).bytes(), "jpg", "image/jpeg");
        }
        if (isPdf(b)) {
            String text = new String(b, StandardCharsets.ISO_8859_1);
            if (text.contains("/JavaScript") || text.contains("/JS ") || text.contains("/JS(") || text.contains("/Launch")
                    || text.contains("/OpenAction") && text.contains("/JS")) {
                throw ApiException.badRequest("El PDF contiene contenido activo no permitido");
            }
            return new Validated(b, "pdf", "application/pdf");
        }
        throw ApiException.badRequest("Formato no permitido. Usa PDF, JPG o PNG.");
    }

    public ImageProcessor.Processed validateImage(MultipartFile file) {
        return images.process(file);
    }

    static boolean isPdf(byte[] b) {
        return b.length > 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-';
    }
}
