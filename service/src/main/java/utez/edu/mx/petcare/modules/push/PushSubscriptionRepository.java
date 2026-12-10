package utez.edu.mx.petcare.modules.push;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {
    Optional<PushSubscription> findByEndpointHash(String hash);

    List<PushSubscription> findByUserId(Long userId);

    long countByUserId(Long userId);
}
