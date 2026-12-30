package tn.esprit.eventservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.RegistrationResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.mapper.RegistrationMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.SessionBookingRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceImplTest {

    private static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    // Fixed instant: 2026-12-25 14:00:00 in Africa/Tunis (UTC+1)
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-25T13:00:00Z"), TUNIS_ZONE);

    @Mock
    private EventRepository eventRepository;

    @Mock
    private RegistrationRepository registrationRepository;

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private WaitingListRepository waitingListRepository;

    @Mock
    private SessionBookingRepository sessionBookingRepository;

    @Mock
    private ITicketService ticketService;

    @Mock
    private WaitingListAllocator waitingListAllocator;

    private RegistrationServiceImpl registrationService;

    @BeforeEach
    void setUp() {
        registrationService = new RegistrationServiceImpl(
                eventRepository,
                registrationRepository,
                ticketRepository,
                waitingListRepository,
                sessionBookingRepository,
                ticketService,
                waitingListAllocator,
                new EventMapper(),
                new RegistrationMapper(),
                event -> {}
        );
        registrationService.setClock(FIXED_CLOCK);
    }

    private Event buildEvent(UUID id, EventStatus status, LocalDate date, String timeRange, int capacity) {
        return Event.builder()
                .id(id)
                .title("BMW Winter Pavilion")
                .category(EventCategory.EXHIBITION)
                .status(status)
                .date(date)
                .timeRange(timeRange)
                .location("BMW Welt Atrium")
                .city("Munich")
                .capacity(capacity)
                .featuredModels(List.of("BMW i7"))
                .imageUrl("/images/pavilion.jpg")
                .description("Evening exhibition showcasing BMW electric flagship models.")
                .createdAt(Instant.parse("2026-12-01T10:00:00Z"))
                .build();
    }

    @Test
    void registerShouldConfirmAndTransitionEventToFullWhenCapacityReached() {
        UUID eventId = UUID.randomUUID();
        Event event = buildEvent(eventId, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 30), "17:00 – 20:00", 5);

        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(event));
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED))
                .thenReturn(4L, 5L);
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-cust-05")).thenReturn(Optional.empty());
        when(registrationRepository.saveAndFlush(any(Registration.class))).thenAnswer(inv -> inv.getArgument(0));
        when(eventRepository.saveAndFlush(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        EventResponse response = registrationService.register(eventId, "  usr-cust-05  ");

        assertThat(event.getStatus()).isEqualTo(EventStatus.FULL);
        assertThat(response.getStatus()).isEqualTo(EventStatus.FULL);
        assertThat(response.getRegisteredCount()).isEqualTo(5L);
        assertThat(response.getRegisteredUserIds()).containsExactly("usr-cust-05");
        verify(registrationRepository).saveAndFlush(any(Registration.class));
        verify(ticketService).issueOrRenewTicket(any(Registration.class), eq(Instant.now(FIXED_CLOCK)));
        verify(eventRepository).saveAndFlush(event);
    }

    @Test
    void registerShouldReactivateCancelledRegistrationAndRefreshTimestamp() {
        UUID eventId = UUID.randomUUID();
        Event event = buildEvent(eventId, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 30), "17:00 – 20:00", 10);
        Instant oldTimestamp = Instant.parse("2026-12-10T09:00:00Z");
        Registration cancelled = Registration.builder()
                .id(UUID.randomUUID())
                .event(event)
                .userId("usr-cust-01")
                .registeredAt(oldTimestamp)
                .status(RegistrationStatus.CANCELLED)
                .build();

        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(event));
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED))
                .thenReturn(2L, 3L);
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-cust-01")).thenReturn(Optional.of(cancelled));
        when(registrationRepository.saveAndFlush(cancelled)).thenReturn(cancelled);

        EventResponse response = registrationService.register(eventId, "usr-cust-01");

        assertThat(cancelled.getStatus()).isEqualTo(RegistrationStatus.CONFIRMED);
        assertThat(cancelled.getRegisteredAt()).isEqualTo(Instant.now(FIXED_CLOCK));
        assertThat(cancelled.getRegisteredAt()).isAfter(oldTimestamp);
        assertThat(response.getRegisteredCount()).isEqualTo(3L);
        assertThat(response.getRegisteredUserIds()).containsExactly("usr-cust-01");
        assertThat(response.getStatus()).isEqualTo(EventStatus.REGISTRATION_OPEN);
        verify(ticketService).issueOrRenewTicket(eq(cancelled), eq(Instant.now(FIXED_CLOCK)));
    }

    @Test
    void registerShouldRejectUpcomingStartedCompletedDuplicateAndFullEvents() {
        UUID eventId = UUID.randomUUID();

        // UPCOMING
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(
                buildEvent(eventId, EventStatus.UPCOMING, LocalDate.of(2026, 12, 30), "17:00 – 20:00", 10)
        ));
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(0L);
        assertThatThrownBy(() -> registrationService.register(eventId, "usr-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("not yet open");

        // Started today (now = 14:00 Tunis, start = 14:00)
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(
                buildEvent(eventId, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 25), "14:00 – 18:00", 10)
        ));
        assertThatThrownBy(() -> registrationService.register(eventId, "usr-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("started");

        // Past / effectively COMPLETED
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(
                buildEvent(eventId, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 24), "10:00 – 12:00", 10)
        ));
        assertThatThrownBy(() -> registrationService.register(eventId, "usr-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("completed");

        // Duplicate confirmed
        Event openEvent = buildEvent(eventId, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 30), "17:00 – 20:00", 10);
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(openEvent));
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-dup")).thenReturn(Optional.of(
                Registration.builder().id(UUID.randomUUID()).event(openEvent).userId("usr-dup").status(RegistrationStatus.CONFIRMED).build()
        ));
        assertThatThrownBy(() -> registrationService.register(eventId, "usr-dup"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already registered");

        // Full
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(10L);
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-new")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> registrationService.register(eventId, "usr-new"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("capacity");

        // Blank userId
        assertThatThrownBy(() -> registrationService.register(eventId, "   "))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void unregisterShouldCancelAndReopenFullEventAndGuardAgainstUsedTicketOrStartedEvent() {
        UUID eventId = UUID.randomUUID();
        Event fullEvent = buildEvent(eventId, EventStatus.FULL, LocalDate.of(2026, 12, 30), "17:00 – 20:00", 5);
        Registration confirmed = Registration.builder()
                .id(UUID.randomUUID())
                .event(fullEvent)
                .userId("usr-1")
                .status(RegistrationStatus.CONFIRMED)
                .registeredAt(Instant.parse("2026-12-20T10:00:00Z"))
                .build();

        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(fullEvent));
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-1")).thenReturn(Optional.of(confirmed));
        when(ticketRepository.findByRegistrationId(confirmed.getId())).thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(4L);

        EventResponse response = registrationService.unregister(eventId, "usr-1");

        assertThat(confirmed.getStatus()).isEqualTo(RegistrationStatus.CANCELLED);
        assertThat(fullEvent.getStatus()).isEqualTo(EventStatus.REGISTRATION_OPEN);
        assertThat(response.getStatus()).isEqualTo(EventStatus.REGISTRATION_OPEN);
        assertThat(response.getRegisteredCount()).isEqualTo(4L);
        assertThat(response.getRegisteredUserIds()).isEmpty();
        verify(registrationRepository, never()).delete(any(Registration.class));

        // Already cancelled
        assertThatThrownBy(() -> registrationService.unregister(eventId, "usr-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already been cancelled");

        // Used ticket blocks cancellation
        confirmed.setStatus(RegistrationStatus.CONFIRMED);
        when(ticketRepository.findByRegistrationId(confirmed.getId()))
                .thenReturn(Optional.of(Ticket.builder().id(UUID.randomUUID()).used(true).build()));
        assertThatThrownBy(() -> registrationService.unregister(eventId, "usr-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("ticket has already been used");

        // Started event blocks cancellation
        fullEvent.setDate(LocalDate.of(2026, 12, 25));
        fullEvent.setTimeRange("13:00 – 18:00");
        assertThatThrownBy(() -> registrationService.unregister(eventId, "usr-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("started");

        // Missing registration
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> registrationService.unregister(eventId, "usr-missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void queryEndpointsShouldPaginateFilterAndReturnUserHistory() {
        UUID eventId = UUID.randomUUID();
        Event event = buildEvent(eventId, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 30), "17:00 – 20:00", 10);
        Registration reg = Registration.builder()
                .id(UUID.randomUUID())
                .event(event)
                .userId("usr-1")
                .status(RegistrationStatus.CONFIRMED)
                .registeredAt(Instant.now(FIXED_CLOCK))
                .build();

        when(eventRepository.existsById(eventId)).thenReturn(true);
        Page<Registration> springPage = new PageImpl<>(List.of(reg), PageRequest.of(0, 10), 1);
        when(registrationRepository.findByEventIdAndStatus(eq(eventId), eq(RegistrationStatus.CONFIRMED), any(Pageable.class)))
                .thenReturn(springPage);

        PageResponse<RegistrationResponse> page = registrationService.getEventRegistrations(
                eventId, RegistrationStatus.CONFIRMED, 1, 10
        );
        assertThat(page.getPage()).isEqualTo(1);
        assertThat(page.getTotal()).isEqualTo(1L);
        assertThat(page.getItems()).hasSize(1);
        assertThat(page.getItems().get(0).getUserId()).isEqualTo("usr-1");

        assertThatThrownBy(() -> registrationService.getEventRegistrations(eventId, null, 0, 10))
                .isInstanceOf(BusinessException.class);

        when(registrationRepository.findByUserId("usr-1")).thenReturn(List.of(reg));
        List<RegistrationResponse> userRegs = registrationService.getUserRegistrations("usr-1");
        assertThat(userRegs).hasSize(1);
        assertThat(userRegs.get(0).getEventId()).isEqualTo(eventId);

        UUID missingEventId = UUID.randomUUID();
        when(eventRepository.existsById(missingEventId)).thenReturn(false);
        assertThatThrownBy(() -> registrationService.getEventRegistrations(missingEventId, null, 1, 10))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
