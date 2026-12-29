package tn.esprit.eventservice.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.eventservice.entity.EventFeedback;
import tn.esprit.eventservice.enums.FeedbackStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventFeedbackRepository extends JpaRepository<EventFeedback, UUID>, JpaSpecificationExecutor<EventFeedback> {

    Optional<EventFeedback> findByRegistrationId(UUID registrationId);

    @Query("""
            select f from EventFeedback f
            join fetch f.registration r
            join fetch r.event e
            where r.event.id = :eventId
              and r.userId = :userId
            """)
    Optional<EventFeedback> findByEventIdAndUserId(
            @Param("eventId") UUID eventId,
            @Param("userId") String userId
    );

    @Query("""
            select f from EventFeedback f
            join fetch f.registration r
            join fetch r.event e
            where f.id = :id
            """)
    Optional<EventFeedback> findByIdWithRegistrationAndEvent(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"registration", "registration.event"})
    @Override
    Page<EventFeedback> findAll(Specification<EventFeedback> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"registration", "registration.event"})
    Page<EventFeedback> findByRegistrationUserIdAndStatusNot(
            String userId,
            FeedbackStatus excludedStatus,
            Pageable pageable
    );

    @Query("""
            select distinct f from EventFeedback f
            join fetch f.registration r
            join fetch r.event e
            left join fetch e.featuredModels
            where r.userId = :userId
              and f.status = tn.esprit.eventservice.enums.FeedbackStatus.PUBLISHED
            """)
    List<EventFeedback> findPublishedByUserIdWithEventAndModels(@Param("userId") String userId);

    long countByRegistrationEventIdAndStatus(UUID eventId, FeedbackStatus status);

    @Query("""
            select count(f),
                   avg(f.overallRating),
                   avg(f.organizationRating),
                   avg(f.activitiesRating),
                   avg(f.venueRating),
                   avg(f.staffRating),
                   sum(case when f.comment is not null and trim(f.comment) <> '' then 1 else 0 end)
            from EventFeedback f
            where f.registration.event.id = :eventId
              and f.status = :status
            """)
    Object[] aggregateSummaryByEventIdAndStatus(
            @Param("eventId") UUID eventId,
            @Param("status") FeedbackStatus status
    );

    @Query("""
            select f.overallRating, count(f)
            from EventFeedback f
            where f.registration.event.id = :eventId
              and f.status = :status
            group by f.overallRating
            """)
    List<Object[]> countRatingDistributionByEventIdAndStatus(
            @Param("eventId") UUID eventId,
            @Param("status") FeedbackStatus status
    );

    @Query("""
            select f.sentiment, count(f)
            from EventFeedback f
            where f.registration.event.id = :eventId
              and f.status = :status
            group by f.sentiment
            """)
    List<Object[]> countSentimentsByEventIdAndStatus(
            @Param("eventId") UUID eventId,
            @Param("status") FeedbackStatus status
    );

    @Query("""
            select f.registration.event.id,
                   count(f),
                   sum(f.overallRating),
                   sum(f.organizationRating),
                   sum(f.activitiesRating),
                   sum(f.venueRating),
                   sum(f.staffRating)
            from EventFeedback f
            where f.registration.event.id in :eventIds
              and f.status = tn.esprit.eventservice.enums.FeedbackStatus.PUBLISHED
            group by f.registration.event.id
            """)
    List<Object[]> aggregatePublishedSumsByEventIds(@Param("eventIds") List<UUID> eventIds);

    @Query("""
            select f.registration.event.id, f.status, count(f)
            from EventFeedback f
            where f.registration.event.id in :eventIds
            group by f.registration.event.id, f.status
            """)
    List<Object[]> countByEventIdsGroupedByStatus(@Param("eventIds") List<UUID> eventIds);

    @Query("""
            select f.overallRating, count(f)
            from EventFeedback f
            where f.registration.event.id in :eventIds
              and f.status = tn.esprit.eventservice.enums.FeedbackStatus.PUBLISHED
            group by f.overallRating
            """)
    List<Object[]> countPublishedRatingDistributionByEventIds(@Param("eventIds") List<UUID> eventIds);

    @Query("""
            select f.registration.event.id, f.sentiment, count(f)
            from EventFeedback f
            where f.registration.event.id in :eventIds
              and f.status = tn.esprit.eventservice.enums.FeedbackStatus.PUBLISHED
            group by f.registration.event.id, f.sentiment
            """)
    List<Object[]> countPublishedSentimentsByEventIds(@Param("eventIds") List<UUID> eventIds);
}
