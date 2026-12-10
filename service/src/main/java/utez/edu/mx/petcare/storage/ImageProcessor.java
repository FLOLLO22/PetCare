package utez.edu.mx.petcare.storage;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import utez.edu.mx.petcare.kernel.ApiException;

import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/**
 * Valida y re-codifica imágenes:
 * - solo JPEG/PNG, verificados por firma binaria (no por la extensión);
 * - rechaza dimensiones excesivas antes de decodificar (evita "bombas" de descompresión);
 * - redimensiona a 1600 px como máximo y re-codifica a JPEG, lo que ELIMINA los metadatos EXIF (incluido GPS).
 */
@Component
public class ImageProcessor {
    public static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final int MAX_INPUT_SIDE = 8000;
    private static final int MAX_OUTPUT_SIDE = 1600;

    public record Processed(byte[] bytes, int width, int height) {
    }

    public Processed process(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Selecciona una imagen");
        }
        if (file.getSize() > MAX_BYTES) {
            throw ApiException.badRequest("La imagen supera los 10 MB");
        }
        byte[] input;
        try {
            input = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("No se pudo leer la imagen");
        }
        if (!isJpeg(input) && !isPng(input)) {
            throw ApiException.badRequest("Formato no permitido. Usa JPG o PNG.");
        }
        BufferedImage source = decode(input);
        BufferedImage scaled = scale(source);
        return new Processed(encodeJpeg(scaled), scaled.getWidth(), scaled.getHeight());
    }

    public static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    public static boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private BufferedImage decode(byte[] input) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw ApiException.badRequest("El archivo no es una imagen válida");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                if (reader.getWidth(0) > MAX_INPUT_SIDE || reader.getHeight(0) > MAX_INPUT_SIDE) {
                    throw ApiException.badRequest("La imagen es demasiado grande (máximo 8000 px por lado)");
                }
                BufferedImage img = reader.read(0);
                if (img == null) {
                    throw ApiException.badRequest("El archivo no es una imagen válida");
                }
                return img;
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw ApiException.badRequest("El archivo no es una imagen válida");
        }
    }

    private BufferedImage scale(BufferedImage src) {
        double ratio = Math.min(1.0, (double) MAX_OUTPUT_SIDE / Math.max(src.getWidth(), src.getHeight()));
        int w = Math.max(1, (int) Math.round(src.getWidth() * ratio));
        int h = Math.max(1, (int) Math.round(src.getHeight() * ratio));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, w, h);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private byte[] encodeJpeg(BufferedImage img) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.85f);
            writer.write(null, new IIOImage(img, null, null), param);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo procesar la imagen", e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
