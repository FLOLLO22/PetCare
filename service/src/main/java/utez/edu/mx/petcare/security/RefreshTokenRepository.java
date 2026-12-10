package utez.edu.mx.petcare.security;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    @Query("select t from RefreshToken t join fetch t.user u where t.tokenHash = :hash")
    Optional<RefreshToken> findByHash(@Param("hash") String hash);

    /**
     * Cierre de sesión, cierre global o reutilización sospechosa: los tokens se BORRAN en lugar de marcarse
     * como revocados, para que no entren en el margen de reutilización que solo aplica a tokens rotados.
     */
    @Modifying
    @Query("delete from RefreshToken t where t.user.id = :userId")
    int deleteAllForUser(@Param("userId") Long userId);

    @Modifying
    @Query("delete from RefreshToken t where t.tokenHash = :hash")
    int deleteByHash(@Param("hash") String hash);

    @Modifying
    @Query("delete from RefreshToken t where t.expiresAt < :limit")
    int deleteExpired(@Param("limit") Instant limit);
}
