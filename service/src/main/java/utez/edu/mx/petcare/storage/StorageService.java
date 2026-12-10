package utez.edu.mx.petcare.storage;

/** Almacenamiento de archivos. "local" para desarrollo; "s3" en AWS (los contenedores no guardan archivos). */
public interface StorageService {
    String save(byte[] content, String extension, String contentType);

    byte[] load(String key);

    void delete(String key);
}
