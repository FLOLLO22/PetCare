package utez.edu.mx.petcare.kernel;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Envoltura uniforme de respuesta (tomada de la referencia pmng), con el estado como código numérico.
 */
public record ApiResponse<T>(String message, T data, boolean error, int status) {

    public static <T> ResponseEntity<ApiResponse<T>> ok(T data) {
        return of(HttpStatus.OK, "Operación exitosa", data);
    }

    public static <T> ResponseEntity<ApiResponse<T>> created(T data) {
        return of(HttpStatus.CREATED, "Registro creado", data);
    }

    public static <T> ResponseEntity<ApiResponse<T>> of(HttpStatus status, String message, T data) {
        return ResponseEntity.status(status).body(new ApiResponse<>(message, data, false, status.value()));
    }

    public static <T> ResponseEntity<ApiResponse<T>> fail(HttpStatus status, String message, T data) {
        return ResponseEntity.status(status).body(new ApiResponse<>(message, data, true, status.value()));
    }
}
