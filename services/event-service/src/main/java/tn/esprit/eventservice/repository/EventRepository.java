package tn.esprit.eventservice.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {

    List<Event> findByDate(LocalDate date);

    List<Event> findByDateBetweenOrderByDateAscIdAsc(LocalDate startDate, LocalDate endDate);

    List<Event> findByCategory(EventCategory category);

    List<Event> findByStatus(EventStatus status);

    long countByCategory(EventCategory category);

    long countByStatus(EventStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Event e WHERE e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") UUID id);

    @Query("SELECT e FROM Event e LEFT JOIN FETCH e.featuredModels WHERE e.id = :id")
    Optional<Event> findByIdWithFeaturedModels(@Param("id") UUID id);

    @Query("""
            SELECT e.id FROM Event e
            WHERE e.date >= :fromDate
              AND e.status IN :statuses
            ORDER BY e.date ASC, e.id ASC
            """)
    List<UUID> findCandidateIds(
            @Param("fromDate") LocalDate fromDate,
            @Param("statuses") List<EventStatus> statuses,
            Pageable pageable
    );

    @Query("""
            SELECT DISTINCT e FROM Event e
            LEFT JOIN FETCH e.featuredModels
            WHERE e.id IN :ids
            ORDER BY e.date ASC, e.id ASC
            """)
    List<Event> findAllByIdInWithFeaturedModels(@Param("ids") List<UUID> ids);
}
