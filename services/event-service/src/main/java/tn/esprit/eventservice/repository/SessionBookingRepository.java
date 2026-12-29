package tn.esprit.eventservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.eventservice.entity.SessionBooking;
import tn.esprit.eventservice.enums.SessionBookingStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SessionBookingRepository extends JpaRepository<SessionBooking, UUID> {

    Optional<SessionBooking> findBySessionIdAndRegistrationId(UUID sessionId, UUID registrationId);

    boolean existsBySessionId(UUID sessionId);

    long countBySessionIdAndStatus(UUID sessionId, SessionBookingStatus status);

    Page<SessionBooking> findBySessionId(UUID sessionId, Pageable pageable);

    Page<SessionBooking> findBySessionIdAndStatus(UUID sessionId, SessionBookingStatus status, Pageable pageable);

    List<SessionBooking> findBySessionIdAndStatus(UUID sessionId, SessionBookingStatus status);

    List<SessionBooking> findByRegistrationIdAndStatus(UUID registrationId, SessionBookingStatus status);

    @Query("""
            select sb from SessionBooking sb
            join fetch sb.session s
            join fetch s.event e
            join fetch sb.registration r
            where r.userId = :userId
              and sb.status = :status
            order by e.date asc, s.startTime asc, sb.id asc
            """)
    List<SessionBooking> findByUserIdAndStatusWithSessionAndEvent(
            @Param("userId") String userId,
            @Param("status") SessionBookingStatus status
    );

    @Query("""
            select sb from SessionBooking sb
            join fetch sb.session s
            join fetch s.event e
            join fetch sb.registration r
            where r.event.id = :eventId
              and r.userId = :userId
              and sb.status = :status
            order by s.startTime asc, sb.id asc
            """)
    List<SessionBooking> findByEventIdAndUserIdAndStatus(
            @Param("eventId") UUID eventId,
            @Param("userId") String userId,
            @Param("status") SessionBookingStatus status
    );

    @Query("""
            select sb.session.id, count(sb)
            from SessionBooking sb
            where sb.session.id in :sessionIds
              and sb.status = :status
            group by sb.session.id
            """)
    List<Object[]> countBySessionIdsAndStatus(
            @Param("sessionIds") List<UUID> sessionIds,
            @Param("status") SessionBookingStatus status
    );
}
