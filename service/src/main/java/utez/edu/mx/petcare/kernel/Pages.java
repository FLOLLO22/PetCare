package utez.edu.mx.petcare.kernel;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Normaliza parámetros de paginación para que ningún listado devuelva más de 100 registros. */
public final class Pages {
    public static final int MAX_SIZE = 100;

    private Pages() {
    }

    public static Pageable of(Integer page, Integer size, Sort sort) {
        int p = page == null || page < 0 ? 0 : page;
        int s = size == null || size < 1 ? 20 : Math.min(size, MAX_SIZE);
        return PageRequest.of(p, s, sort);
    }
}
