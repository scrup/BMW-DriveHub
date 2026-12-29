package tn.esprit.eventservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.enums.RegistrationStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RegistrationRepository extends JpaRepository<Registration, UUID> {

    List<Registration> findByEventId(UUID eventId);

    Page<Registration> findByEventId(UUID eventId, Pageable pageable);

    List<Registration> findByUserId(String userId);

    Optional<Registration> findByEventIdAndUserId(UUID eventId, String userId);

    boolean existsByEventIdAndUserId(UUID eventId, String userId);

    List<Registration> findByEventIdAndStatus(UUID eventId, RegistrationStatus status);

    Page<Registration> findByEventIdAndStatus(UUID eventId, RegistrationStatus status, Pageable pageable);

    long countByEventIdAndStatus(UUID eventId, RegistrationStatus status);

    @Query("""
            SELECT r.userId
            FROM Registration r
            WHERE r.event.id = :eventId
              AND r.status = tn.esprit.eventservice.enums.RegistrationStatus.CONFIRMED
            """)
    List<String> findConfirmedUserIdsByEventId(@Param("eventId") UUID eventId);

    @Query("""
            SELECT r.event.id, COUNT(r)
            FROM Registration r
            WHERE r.event.id IN :eventIds
              AND r.status = tn.esprit.eventservice.enums.RegistrationStatus.CONFIRMED
            GROUP BY r.event.id
            """)
    List<Object[]> countConfirmedByEventIds(@Param("eventIds") List<UUID> eventIds);

    @Query("""
            SELECT r.event.id
            FROM Registration r
            WHERE r.userId = :userId
              AND r.event.id IN :eventIds
              AND r.status = tn.esprit.eventservice.enums.RegistrationStatus.CONFIRMED
            """)
    List<UUID> findConfirmedEventIdsByUserIdAndEventIds(
            @Param("userId") String userId,
            @Param("eventIds") List<UUID> eventIds
    );

    @Query("""
            SELECT r.event.id, COUNT(r)
            FROM Registration r
            WHERE r.event.id IN :eventIds
              AND r.status = tn.esprit.eventservice.enums.RegistrationStatus.CONFIRMED
              AND r.registeredAt >= :since
            GROUP BY r.event.id
            """)
    List<Object[]> countRecentConfirmedByEventIds(
            @Param("eventIds") List<UUID> eventIds,
            @Param("since") Instant since
    );

    @Query("""
            SELECT DISTINCT r
            FROM Registration r
            JOIN FETCH r.event e
            LEFT JOIN FETCH e.featuredModels
            LEFT JOIN FETCH r.ticket t
            WHERE r.userId = :userId
              AND r.status = tn.esprit.eventservice.enums.RegistrationStatus.CONFIRMED
            """)
    List<Registration> findConfirmedByUserIdWithEventAndModels(@Param("userId") String userId);

    @Query("""
            SELECT r.event.id, r.status, COUNT(r)
            FROM Registration r
            WHERE r.event.id IN :eventIds
            GROUP BY r.event.id, r.status
            """)
    List<Object[]> countByEventIdsGroupedByStatus(@Param("eventIds") List<UUID> eventIds);
}
