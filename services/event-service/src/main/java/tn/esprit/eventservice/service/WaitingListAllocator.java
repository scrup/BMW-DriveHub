package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared acyclic helper managing waiting list offer expiration and FIFO seat allocation.
 * <p>
 * All mutating allocation methods expect the caller to already hold the pessimistic write lock
 * on {@link Event} ({@link EventRepository#findByIdForUpdate(UUID)}).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WaitingListAllocator {

    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final WaitingListRepository waitingListRepository;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    @Value("${event.waiting-list.offer-duration-hours:24}")
    private long offerDurationHours = 24L;

    // Overridable in unit tests for deterministic behavior.
    private Clock clock;

    public long countActiveOffers(UUID eventId, Instant nowInstant) {
        return waitingListRepository.countByEventIdAndStatusAndExpiresAtAfter(
                eventId, WaitingListStatus.OFFERED, nowInstant
        );
    }

    /**
     * Expires stale OFFERED entries and allocates any available spots in strict FIFO order
     * (joinedAt ASC, id ASC). Caller must hold {@code findByIdForUpdate} on {@code event}.
     */
    @Transactional
    public AllocationResult expireAndAllocate(Event event, ZonedDateTime now) {
        Instant nowInstant = now.toInstant();
        UUID eventId = event.getId();

        List<WaitingListEntry> expiredOffers = waitingListRepository.findExpiredOffersByEventId(eventId, nowInstant);
        for (WaitingListEntry expired : expiredOffers) {
            expired.setStatus(WaitingListStatus.EXPIRED);
            expired.setExpiresAt(nowInstant);
            waitingListRepository.saveAndFlush(expired);
            eventPublisher.publishEvent(new NotificationCommand(
                    expired.getUserId(),
                    eventId,
                    NotificationType.WAITING_LIST_EXPIRED,
                    "Waiting list offer expired: " + event.getTitle(),
                    "Your waiting list offer for " + event.getTitle() + " has expired.",
                    "/events/" + eventId,
                    "WL_EXPIRED:" + eventId + ":" + expired.getUserId() + ":" + nowInstant.toEpochMilli()
            ));
        }

        long confirmedCount = registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        long activeOffers = countActiveOffers(eventId, nowInstant);

        // Never allocate offers or mutate status for CANCELLED, POSTPONED, COMPLETED, or started events.
        if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.POSTPONED) {
            return new AllocationResult(expiredOffers.size(), 0, confirmedCount, activeOffers);
        }

        Instant eventStart = resolveEventStartInstant(event);
        boolean startedOrCompleted = event.getStatus() == EventStatus.COMPLETED
                || (eventStart != null && !eventStart.isAfter(nowInstant));

        int offeredNow = 0;
        if (!startedOrCompleted && eventStart != null) {
            long available = Math.max(0L, event.getCapacity() - confirmedCount - activeOffers);
            if (available > 0) {
                List<WaitingListEntry> queue = waitingListRepository
                        .findByEventIdAndStatusOrderByJoinedAtAscIdAsc(eventId, WaitingListStatus.WAITING);
                Instant rawExpiry = nowInstant.plus(Duration.ofHours(Math.max(1L, offerDurationHours)));
                Instant cappedExpiry = rawExpiry.isAfter(eventStart) ? eventStart : rawExpiry;

                for (WaitingListEntry entry : queue) {
                    if (available <= 0) {
                        break;
                    }
                    entry.setStatus(WaitingListStatus.OFFERED);
                    entry.setOfferedAt(nowInstant);
                    entry.setExpiresAt(cappedExpiry);
                    waitingListRepository.saveAndFlush(entry);
                    eventPublisher.publishEvent(new NotificationCommand(
                            entry.getUserId(),
                            eventId,
                            NotificationType.WAITING_LIST_OFFERED,
                            "Spot available: " + event.getTitle(),
                            "A spot is now reserved for you at " + event.getTitle() + ". Confirm before " + cappedExpiry + ".",
                            "/events/" + eventId + "/waiting-list",
                            "WL_OFFERED:" + eventId + ":" + entry.getUserId() + ":" + nowInstant.toEpochMilli()
                    ));
                    available--;
                    activeOffers++;
                    offeredNow++;
                }
            }

            if (confirmedCount + activeOffers >= event.getCapacity()) {
                if (event.getStatus() != EventStatus.FULL) {
                    event.setStatus(EventStatus.FULL);
                    eventRepository.saveAndFlush(event);
                }
            } else if (event.getStatus() == EventStatus.FULL) {
                event.setStatus(EventStatus.REGISTRATION_OPEN);
                eventRepository.saveAndFlush(event);
            }
        }

        return new AllocationResult(expiredOffers.size(), offeredNow, confirmedCount, activeOffers);
    }

    /**
     * Finds events with expired offers and processes each event in its own short transaction
     * with pessimistic locking on {@link Event}.
     */
    public int processExpiredOffers() {
        ZonedDateTime now = currentDateTime();
        List<UUID> eventIds = waitingListRepository.findEventIdsWithExpiredOffers(now.toInstant());
        int totalExpired = 0;

        for (UUID eventId : eventIds) {
            Integer expiredForEvent = transactionTemplate.execute(status ->
                    eventRepository.findByIdForUpdate(eventId)
                            .map(event -> {
                                if (event.getStatus() == EventStatus.POSTPONED || event.getStatus() == EventStatus.CANCELLED) {
                                    return 0;
                                }
                                AllocationResult result = expireAndAllocate(event, currentDateTime());
                                if (result.expiredCount() > 0 || result.offeredCount() > 0) {
                                    log.info(
                                            "Waiting list processed for event {}: expired={}, newlyOffered={}",
                                            eventId, result.expiredCount(), result.offeredCount()
                                    );
                                }
                                return result.expiredCount();
                            })
                            .orElse(0)
            );
            totalExpired += expiredForEvent != null ? expiredForEvent : 0;
        }
        return totalExpired;
    }

    public Instant resolveEventStartInstant(Event event) {
        if (event == null || event.getDate() == null || event.getTimeRange() == null) {
            return null;
        }
        Matcher matcher = TIME_RANGE_PATTERN.matcher(event.getTimeRange().trim());
        if (!matcher.matches()) {
            return null;
        }
        LocalTime startTime = LocalTime.of(
                Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2))
        );
        return ZonedDateTime.of(event.getDate(), startTime, resolveZoneId()).toInstant();
    }

    public boolean hasEventStarted(Event event, ZonedDateTime now) {
        if (event == null || event.getDate() == null) {
            return false;
        }
        LocalDate today = now.toLocalDate();
        if (event.getDate().isBefore(today)) {
            return true;
        }
        if (event.getDate().isAfter(today)) {
            return false;
        }
        Instant startInstant = resolveEventStartInstant(event);
        return startInstant != null && !startInstant.isAfter(now.toInstant());
    }

    public ZonedDateTime currentDateTime() {
        ZoneId zoneId = resolveZoneId();
        Clock effectiveClock = this.clock != null ? this.clock : Clock.system(zoneId);
        return ZonedDateTime.now(effectiveClock).withZoneSameInstant(zoneId);
    }

    public ZoneId resolveZoneId() {
        return ZoneId.of(timezone != null && !timezone.isBlank() ? timezone.trim() : "Africa/Tunis");
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }

    void setOfferDurationHours(long offerDurationHours) {
        this.offerDurationHours = offerDurationHours;
    }

    public record AllocationResult(int expiredCount, int offeredCount, long confirmedCount, long activeOffers) {
    }
}
