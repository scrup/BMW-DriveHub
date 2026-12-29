package tn.esprit.eventservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.WaitingListStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WaitingListRepository extends JpaRepository<WaitingListEntry, UUID> {

    Optional<WaitingListEntry> findByEventIdAndUserId(UUID eventId, String userId);

    boolean existsByEventId(UUID eventId);

    List<WaitingListEntry> findByUserId(String userId);

    Page<WaitingListEntry> findByEventId(UUID eventId, Pageable pageable);

    Page<WaitingListEntry> findByEventIdAndStatus(UUID eventId, WaitingListStatus status, Pageable pageable);

    List<WaitingListEntry> findByEventIdAndStatusOrderByJoinedAtAscIdAsc(UUID eventId, WaitingListStatus status);

    long countByEventIdAndStatus(UUID eventId, WaitingListStatus status);

    long countByEventIdAndStatusAndExpiresAtAfter(UUID eventId, WaitingListStatus status, Instant now);

    @Query("""
            SELECT w
            FROM WaitingListEntry w
            WHERE w.event.id = :eventId
              AND w.status = tn.esprit.eventservice.enums.WaitingListStatus.OFFERED
              AND w.expiresAt <= :now
            """)
    List<WaitingListEntry> findExpiredOffersByEventId(@Param("eventId") UUID eventId, @Param("now") Instant now);

    @Query("""
            SELECT DISTINCT w.event.id
            FROM WaitingListEntry w
            WHERE w.status = tn.esprit.eventservice.enums.WaitingListStatus.OFFERED
              AND w.expiresAt <= :now
            """)
    List<UUID> findEventIdsWithExpiredOffers(@Param("now") Instant now);

    @Query("""
            SELECT COUNT(w)
            FROM WaitingListEntry w
            WHERE w.event.id = :eventId
              AND w.status = tn.esprit.eventservice.enums.WaitingListStatus.WAITING
              AND (w.joinedAt < :joinedAt OR (w.joinedAt = :joinedAt AND w.id < :entryId))
            """)
    long countWaitingAhead(
            @Param("eventId") UUID eventId,
            @Param("joinedAt") Instant joinedAt,
            @Param("entryId") UUID entryId
    );

    @Query("""
            SELECT w.event.id, COUNT(w)
            FROM WaitingListEntry w
            WHERE w.event.id IN :eventIds
              AND w.status = tn.esprit.eventservice.enums.WaitingListStatus.OFFERED
              AND w.expiresAt > :now
            GROUP BY w.event.id
            """)
    List<Object[]> countActiveOffersByEventIds(@Param("eventIds") List<UUID> eventIds, @Param("now") Instant now);

    @Query("""
            SELECT w.event.id, w.status, COUNT(w)
            FROM WaitingListEntry w
            WHERE w.event.id IN :eventIds
            GROUP BY w.event.id, w.status
            """)
    List<Object[]> countByEventIdsGroupedByStatus(@Param("eventIds") List<UUID> eventIds);

    List<WaitingListEntry> findByEventIdInAndOfferedAtIsNotNull(List<UUID> eventIds);
}
