package tn.esprit.eventservice.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.RegistrationStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    Optional<Ticket> findByTicketCode(String ticketCode);

    Optional<Ticket> findByRegistrationId(UUID registrationId);

    boolean existsByRegistrationId(UUID registrationId);

    boolean existsByTicketCode(String ticketCode);

    List<Ticket> findByRegistrationEventId(UUID eventId);

    long countByRegistrationEventIdAndUsedTrue(UUID eventId);

    long countByRegistrationEventIdAndRegistrationStatusAndUsedFalse(UUID eventId, RegistrationStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Ticket t WHERE t.ticketCode = :ticketCode")
    Optional<Ticket> findByTicketCodeForUpdate(@Param("ticketCode") String ticketCode);

    @Query("""
            SELECT t.registration.event.id, COUNT(t)
            FROM Ticket t
            WHERE t.registration.event.id IN :eventIds
              AND t.used = true
            GROUP BY t.registration.event.id
            """)
    List<Object[]> countUsedByEventIds(@Param("eventIds") List<UUID> eventIds);
}
