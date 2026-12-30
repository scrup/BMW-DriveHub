package tn.esprit.eventservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.eventservice.entity.Favorite;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FavoriteRepository extends JpaRepository<Favorite, UUID> {

    Optional<Favorite> findByEventIdAndUserId(UUID eventId, String userId);

    boolean existsByEventIdAndUserId(UUID eventId, String userId);

    long countByEventId(UUID eventId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Favorite f WHERE f.event.id = :eventId")
    int deleteByEventId(@Param("eventId") UUID eventId);

    @Query("""
            SELECT DISTINCT f
            FROM Favorite f
            JOIN FETCH f.event e
            LEFT JOIN FETCH e.featuredModels
            WHERE f.userId = :userId
            """)
    List<Favorite> findAllByUserIdWithEventAndModels(@Param("userId") String userId);

    @Query("""
            SELECT f.event.id
            FROM Favorite f
            WHERE f.userId = :userId
            ORDER BY f.createdAt DESC, f.id ASC
            """)
    List<UUID> findEventIdsByUserId(@Param("userId") String userId);

    // Prepared for future recommendation & notification modules (never exposed publicly via REST).
    @Query("""
            SELECT f.event.category, COUNT(f)
            FROM Favorite f
            WHERE f.userId = :userId
            GROUP BY f.event.category
            """)
    List<Object[]> countFavoriteCategoriesByUserId(@Param("userId") String userId);

    @Query("""
            SELECT f.userId
            FROM Favorite f
            WHERE f.event.id = :eventId
            """)
    List<String> findUserIdsByEventId(@Param("eventId") UUID eventId);

    @Query("""
            SELECT f.event.id, COUNT(f)
            FROM Favorite f
            WHERE f.event.id IN :eventIds
            GROUP BY f.event.id
            """)
    List<Object[]> countByEventIds(@Param("eventIds") List<UUID> eventIds);

    @Query("""
            SELECT f.event.id, COUNT(f)
            FROM Favorite f
            WHERE f.event.id IN :eventIds
              AND f.createdAt >= :since
            GROUP BY f.event.id
            """)
    List<Object[]> countRecentByEventIds(
            @Param("eventIds") List<UUID> eventIds,
            @Param("since") Instant since
    );
}
