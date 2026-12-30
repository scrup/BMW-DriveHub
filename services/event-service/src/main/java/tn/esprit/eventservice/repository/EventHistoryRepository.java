package tn.esprit.eventservice.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.eventservice.entity.EventHistory;

import java.util.List;
import java.util.UUID;

public interface EventHistoryRepository extends JpaRepository<EventHistory, UUID> {

    List<EventHistory> findByEventIdOrderByPerformedAtDescIdAsc(UUID eventId);

    List<EventHistory> findByEventIdInOrderByPerformedAtDescIdAsc(List<UUID> eventIds);

    boolean existsByEventId(UUID eventId);
}
