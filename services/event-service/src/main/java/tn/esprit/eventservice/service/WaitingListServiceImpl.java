package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.WaitingListEntryResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.mapper.WaitingListMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WaitingListServiceImpl implements IWaitingListService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_USER_ID_LENGTH = 64;
    private static final Sort FIFO_SORT =
            Sort.by(Sort.Direction.ASC, "joinedAt").and(Sort.by(Sort.Direction.ASC, "id"));

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final WaitingListRepository waitingListRepository;
    private final ITicketService ticketService;
    private final WaitingListAllocator waitingListAllocator;
    private final EventMapper eventMapper;
    private final WaitingListMapper waitingListMapper;

    @Override
    @Transactional
    public WaitingListEntryResponse joinWaitingList(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        ZonedDateTime now = waitingListAllocator.currentDateTime();
        Instant nowInstant = now.toInstant();

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException(
                    "EVENT_CANCELLED",
                    "Cannot join the waiting list for a cancelled event."
            );
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException(
                    "EVENT_POSTPONED",
                    "Waiting list is suspended while the event is postponed."
            );
        }
        if (event.getStatus() == EventStatus.COMPLETED || waitingListAllocator.hasEventStarted(event, now)) {
            throw new ConflictException(
                    "EVENT_ALREADY_STARTED",
                    "Cannot join the waiting list for an event that has started or completed."
            );
        }

        // Release any stale expired offers first so capacity calculation is accurate.
        WaitingListAllocator.AllocationResult allocation = waitingListAllocator.expireAndAllocate(event, now);

        Optional<Registration> regOpt = registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId);
        if (regOpt.isPresent() && regOpt.get().getStatus() == RegistrationStatus.CONFIRMED) {
            throw new ConflictException(
                    "ALREADY_REGISTERED",
                    "You are already registered for this event."
            );
        }

        long occupiedSpots = allocation.confirmedCount() + allocation.activeOffers();
        if (occupiedSpots < event.getCapacity() && event.getStatus() != EventStatus.FULL) {
            throw new ConflictException(
                    "EVENT_NOT_FULL",
                    "Spots are currently available for this event; please register directly."
            );
        }

        Optional<WaitingListEntry> existingOpt = waitingListRepository.findByEventIdAndUserId(eventId, normalizedUserId);
        WaitingListEntry entry;
        if (existingOpt.isPresent()) {
            WaitingListEntry existing = existingOpt.get();
            if (existing.getStatus() == WaitingListStatus.WAITING) {
                throw new ConflictException(
                        "ALREADY_ON_WAITING_LIST",
                        "You are already on the waiting list for this event."
                );
            }
            if (existing.getStatus() == WaitingListStatus.OFFERED) {
                throw new ConflictException(
                        "OFFER_ALREADY_AVAILABLE",
                        "A spot has already been offered to you. Please accept or decline it."
                );
            }
            // Re-joining after CANCELLED, EXPIRED, or prior CONFIRMED (now cancelled) moves user to the end of FIFO queue.
            existing.setStatus(WaitingListStatus.WAITING);
            existing.setJoinedAt(nowInstant);
            existing.setOfferedAt(null);
            existing.setExpiresAt(null);
            entry = waitingListRepository.saveAndFlush(existing);
        } else {
            entry = waitingListRepository.saveAndFlush(WaitingListEntry.builder()
                    .event(event)
                    .userId(normalizedUserId)
                    .joinedAt(nowInstant)
                    .status(WaitingListStatus.WAITING)
                    .build());
        }

        Long position = computePosition(entry);
        return waitingListMapper.toResponse(entry, position);
    }

    @Override
    @Transactional
    public void leaveWaitingList(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        WaitingListEntry entry = waitingListRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .orElseThrow(() -> entryNotFound(eventId));

        if (entry.getStatus() == WaitingListStatus.CANCELLED || entry.getStatus() == WaitingListStatus.EXPIRED) {
            throw new ConflictException(
                    "WAITING_LIST_ENTRY_INACTIVE",
                    "You are no longer active on this waiting list."
            );
        }
        if (entry.getStatus() == WaitingListStatus.CONFIRMED) {
            throw new ConflictException(
                    "WAITING_LIST_ALREADY_CONFIRMED",
                    "This waiting list entry has already been confirmed as a registration."
            );
        }

        boolean wasOffered = entry.getStatus() == WaitingListStatus.OFFERED;
        entry.setStatus(WaitingListStatus.CANCELLED);
        entry.setOfferedAt(null);
        entry.setExpiresAt(null);
        waitingListRepository.saveAndFlush(entry);

        if (wasOffered) {
            waitingListAllocator.expireAndAllocate(event, waitingListAllocator.currentDateTime());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public WaitingListEntryResponse getMyWaitingListEntry(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        WaitingListEntry entry = waitingListRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .orElseThrow(() -> entryNotFound(eventId));

        return waitingListMapper.toResponse(entry, computePosition(entry));
    }

    @Override
    @Transactional(readOnly = true)
    public List<WaitingListEntryResponse> getMyWaitingLists(String userId) {
        String normalizedUserId = normalizeUserId(userId);
        return waitingListRepository.findByUserId(normalizedUserId).stream()
                .sorted(Comparator.comparing(WaitingListEntry::getJoinedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(WaitingListEntry::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(entry -> waitingListMapper.toResponse(entry, computePosition(entry)))
                .toList();
    }

    @Override
    @Transactional
    public EventResponse acceptOffer(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        ZonedDateTime now = waitingListAllocator.currentDateTime();
        Instant nowInstant = now.toInstant();

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException(
                    "EVENT_CANCELLED",
                    "Cannot confirm a waiting list offer for a cancelled event."
            );
        }
        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException(
                    "EVENT_POSTPONED",
                    "Waiting list offers are suspended while the event is postponed."
            );
        }
        if (event.getStatus() == EventStatus.COMPLETED || waitingListAllocator.hasEventStarted(event, now)) {
            throw new ConflictException(
                    "EVENT_ALREADY_STARTED",
                    "Cannot confirm a waiting list offer after the event has started or completed."
            );
        }

        WaitingListEntry entry = waitingListRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .orElseThrow(() -> entryNotFound(eventId));

        if (entry.getStatus() != WaitingListStatus.OFFERED) {
            throw new ConflictException(
                    "NO_ACTIVE_OFFER",
                    "There is no active spot offer to accept for this event."
            );
        }
        if (entry.getExpiresAt() == null || !entry.getExpiresAt().isAfter(nowInstant)) {
            throw new ConflictException(
                    "OFFER_EXPIRED",
                    "Your waiting list offer has expired."
            );
        }

        // Prevent duplicate confirmed registration or exceeding capacity defensively.
        Optional<Registration> regOpt = registrationRepository.findByEventIdAndUserId(eventId, normalizedUserId);
        if (regOpt.isPresent() && regOpt.get().getStatus() == RegistrationStatus.CONFIRMED) {
            throw new ConflictException("ALREADY_REGISTERED", "User is already registered for this event.");
        }

        long confirmedCount = registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        if (confirmedCount >= event.getCapacity()) {
            throw new ConflictException("EVENT_FULL", "This event has reached maximum guest capacity.");
        }

        entry.setStatus(WaitingListStatus.CONFIRMED);
        waitingListRepository.saveAndFlush(entry);

        Registration savedRegistration;
        if (regOpt.isPresent()) {
            Registration cancelled = regOpt.get();
            cancelled.setStatus(RegistrationStatus.CONFIRMED);
            cancelled.setRegisteredAt(nowInstant);
            savedRegistration = registrationRepository.saveAndFlush(cancelled);
        } else {
            savedRegistration = registrationRepository.saveAndFlush(Registration.builder()
                    .event(event)
                    .userId(normalizedUserId)
                    .registeredAt(nowInstant)
                    .status(RegistrationStatus.CONFIRMED)
                    .build());
        }

        ticketService.issueOrRenewTicket(savedRegistration, nowInstant);

        long newConfirmedCount = registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED);
        long remainingOffers = waitingListAllocator.countActiveOffers(eventId, nowInstant);
        if (newConfirmedCount + remainingOffers >= event.getCapacity()) {
            event.setStatus(EventStatus.FULL);
            eventRepository.saveAndFlush(event);
        } else if (event.getStatus() == EventStatus.FULL) {
            event.setStatus(EventStatus.REGISTRATION_OPEN);
            eventRepository.saveAndFlush(event);
        }

        return eventMapper.toResponse(event, newConfirmedCount, List.of(normalizedUserId));
    }

    @Override
    @Transactional
    public WaitingListEntryResponse declineOffer(UUID eventId, String userId) {
        String normalizedUserId = normalizeUserId(userId);
        Event event = eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> eventNotFound(eventId));

        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("EVENT_CANCELLED", "Cannot decline offers for a cancelled event.");
        }
        WaitingListEntry entry = waitingListRepository.findByEventIdAndUserId(eventId, normalizedUserId)
                .orElseThrow(() -> entryNotFound(eventId));

        if (entry.getStatus() != WaitingListStatus.OFFERED) {
            throw new ConflictException(
                    "NO_ACTIVE_OFFER",
                    "There is no active spot offer to decline for this event."
            );
        }

        entry.setStatus(WaitingListStatus.CANCELLED);
        entry.setOfferedAt(null);
        entry.setExpiresAt(null);
        WaitingListEntry saved = waitingListRepository.saveAndFlush(entry);

        // Immediately offer the freed spot to the next FIFO waiting client (or reopen the event).
        waitingListAllocator.expireAndAllocate(event, waitingListAllocator.currentDateTime());

        return waitingListMapper.toResponse(saved, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<WaitingListEntryResponse> getEventWaitingList(
            UUID eventId,
            WaitingListStatus status,
            int page,
            int pageSize
    ) {
        if (!eventRepository.existsById(eventId)) {
            throw eventNotFound(eventId);
        }
        if (page < 1) {
            throw new BusinessException("INVALID_PAGINATION", "Page number must be greater than or equal to 1.");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BusinessException(
                    "INVALID_PAGINATION",
                    "Page size must be between 1 and " + MAX_PAGE_SIZE + "."
            );
        }

        Pageable pageable = PageRequest.of(page - 1, pageSize, FIFO_SORT);
        Page<WaitingListEntry> springPage = (status == null)
                ? waitingListRepository.findByEventId(eventId, pageable)
                : waitingListRepository.findByEventIdAndStatus(eventId, status, pageable);

        List<WaitingListEntryResponse> items = springPage.getContent().stream()
                .map(entry -> waitingListMapper.toResponse(entry, computePosition(entry)))
                .toList();
        return PageResponse.from(springPage, items);
    }

    private Long computePosition(WaitingListEntry entry) {
        if (entry.getStatus() != WaitingListStatus.WAITING || entry.getEvent() == null || entry.getId() == null) {
            return null;
        }
        return waitingListRepository.countWaitingAhead(
                entry.getEvent().getId(), entry.getJoinedAt(), entry.getId()
        ) + 1L;
    }

    private String normalizeUserId(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            throw new BusinessException("INVALID_USER_ID", "User identifier is required.");
        }
        String trimmed = userId.trim();
        if (trimmed.length() > MAX_USER_ID_LENGTH) {
            throw new BusinessException(
                    "INVALID_USER_ID",
                    "User identifier must not exceed " + MAX_USER_ID_LENGTH + " characters."
            );
        }
        return trimmed;
    }

    private ResourceNotFoundException eventNotFound(UUID eventId) {
        return new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found: " + eventId);
    }

    private ResourceNotFoundException entryNotFound(UUID eventId) {
        return new ResourceNotFoundException(
                "WAITING_LIST_ENTRY_NOT_FOUND",
                "No waiting list entry found for this user and event: " + eventId
        );
    }
}
