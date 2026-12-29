package tn.esprit.eventservice.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.enums.SessionStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventSessionRepository extends JpaRepository<EventSession, UUID> {

    List<EventSession> findByEventIdOrderByStartTimeAscIdAsc(UUID eventId);

    List<EventSession> findByEventIdAndStatusOrderByStartTimeAscIdAsc(UUID eventId, SessionStatus status);

    @Query("select s.event.id from EventSession s where s.id = :id")
    Optional<UUID> findEventIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from EventSession s where s.id = :id")
    Optional<EventSession> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from EventSession s where s.event.id = :eventId order by s.startTime asc, s.id asc")
    List<EventSession> findByEventIdForUpdate(@Param("eventId") UUID eventId);

    boolean existsByEventId(UUID eventId);

    @Query("select s from EventSession s join fetch s.event e where e.id in :eventIds order by e.date asc, s.startTime asc, s.id asc")
    List<EventSession> findByEventIdInWithEvent(@Param("eventIds") List<UUID> eventIds);
}
