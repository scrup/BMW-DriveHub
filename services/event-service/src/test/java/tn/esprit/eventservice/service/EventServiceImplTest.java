package tn.esprit.eventservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.repository.EventHistoryRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.EventSessionRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceImplTest {

    private static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    // Fixed instant: 2026-12-25 14:00:00 in Africa/Tunis (UTC+1)
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-25T13:00:00Z"), TUNIS_ZONE);

    @Mock
    private EventRepository eventRepository;

    @Mock
    private RegistrationRepository registrationRepository;

    @Mock
    private WaitingListRepository waitingListRepository;

    @Mock
    private EventHistoryRepository eventHistoryRepository;

    @Mock
    private EventSessionRepository eventSessionRepository;

    @Mock
    private FavoriteRepository favoriteRepository;

    @Mock
    private WaitingListAllocator waitingListAllocator;

    private EventServiceImpl eventService;

    @BeforeEach
    void setUp() {
        eventService = new EventServiceImpl(
                eventRepository,
                registrationRepository,
                waitingListRepository,
                eventHistoryRepository,
                eventSessionRepository,
                favoriteRepository,
                waitingListAllocator,
                new EventMapper(),
                event -> {}
        );
        eventService.setClock(FIXED_CLOCK);
    }

    private EventRequest validRequest(LocalDate date, String timeRange, EventStatus status) {
        return EventRequest.builder()
                .title("  BMW M Winter Showcase  ")
                .category(EventCategory.EXHIBITION)
                .status(status)
                .date(date)
                .timeRange(timeRange)
                .location("BMW Welt Atrium")
                .city("Munich")
                .capacity(50)
                .featuredModels(new ArrayList<>(List.of(" BMW M3 Competition ", " ")))
                .imageUrl("/images/showcase.jpg")
                .description("Private evening showcase featuring BMW M performance vehicles.")
                .build();
    }

    @Test
    void createEventShouldNormalizeFieldsAndPersistValidFutureEvent() {
        EventRequest request = validRequest(LocalDate.of(2026, 12, 26), "17:00 - 21:30", EventStatus.REGISTRATION_OPEN);
        when(eventRepository.save(any(Event.class))).thenAnswer(invocation -> {
            Event saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            saved.setCreatedAt(Instant.now(FIXED_CLOCK));
            return saved;
        });

        EventResponse response = eventService.createEvent(request);

        assertThat(response.getTitle()).isEqualTo("BMW M Winter Showcase");
        assertThat(response.getTimeRange()).isEqualTo("17:00 – 21:30");
        assertThat(response.getFeaturedModels()).containsExactly("BMW M3 Competition");
        assertThat(response.getRegisteredCount()).isZero();
        assertThat(response.getRegisteredUserIds()).isEmpty();
    }

    @Test
    void createEventShouldRejectPastDatePastStartTimeInvalidTimeRangeAndInitialStatuses() {
        assertThatThrownBy(() -> eventService.createEvent(
                validRequest(LocalDate.of(2026, 12, 24), "17:00 - 20:00", EventStatus.UPCOMING)
        )).isInstanceOf(BusinessException.class).hasMessageContaining("past");

        assertThatThrownBy(() -> eventService.createEvent(
                validRequest(LocalDate.of(2026, 12, 25), "13:30 - 16:00", EventStatus.UPCOMING)
        )).isInstanceOf(BusinessException.class).hasMessageContaining("past");

        assertThatThrownBy(() -> eventService.createEvent(
                validRequest(LocalDate.of(2026, 12, 26), "18:00 - 18:00", EventStatus.UPCOMING)
        )).isInstanceOf(BusinessException.class).hasMessageContaining("after start time");

        assertThatThrownBy(() -> eventService.createEvent(
                validRequest(LocalDate.of(2026, 12, 26), "20:00 - 17:00", EventStatus.UPCOMING)
        )).isInstanceOf(BusinessException.class).hasMessageContaining("after start time");

        assertThatThrownBy(() -> eventService.createEvent(
                validRequest(LocalDate.of(2026, 12, 26), "5pm to 8pm", EventStatus.UPCOMING)
        )).isInstanceOf(BusinessException.class).hasMessageContaining("format");

        assertThatThrownBy(() -> eventService.createEvent(
                validRequest(LocalDate.of(2026, 12, 26), "17:00 - 20:00", EventStatus.FULL)
        )).isInstanceOf(BusinessException.class).hasMessageContaining("UPCOMING or REGISTRATION_OPEN");

        assertThatThrownBy(() -> eventService.createEvent(
                validRequest(LocalDate.of(2026, 12, 26), "17:00 - 20:00", EventStatus.COMPLETED)
        )).isInstanceOf(BusinessException.class).hasMessageContaining("UPCOMING or REGISTRATION_OPEN");
    }

    @Test
    void updateEventShouldEnforceLockCapacityFullReopeningAndCompletedGuard() {
        UUID id = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-01T10:00:00Z");
        Event existing = Event.builder()
                .id(id)
                .title("Original Event")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.of(2026, 12, 28))
                .timeRange("10:00 – 12:00")
                .location("Showroom")
                .city("Tunis")
                .capacity(20)
                .featuredModels(new ArrayList<>(List.of("BMW i7")))
                .imageUrl("/img.jpg")
                .description("Original description long enough.")
                .createdAt(createdAt)
                .build();

        when(eventRepository.findByIdForUpdate(id)).thenReturn(Optional.of(existing));
        when(registrationRepository.countByEventIdAndStatus(id, RegistrationStatus.CONFIRMED)).thenReturn(15L);

        // Cannot manually force FULL when spots remain available
        EventRequest manualFull = validRequest(LocalDate.of(2026, 12, 28), "10:00 - 12:00", EventStatus.FULL);
        manualFull.setCapacity(20);
        assertThatThrownBy(() -> eventService.updateEvent(id, manualFull))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("FULL");

        // Capacity below confirmed registrations
        EventRequest tooSmall = validRequest(LocalDate.of(2026, 12, 28), "10:00 - 12:00", EventStatus.REGISTRATION_OPEN);
        tooSmall.setCapacity(10);
        assertThatThrownBy(() -> eventService.updateEvent(id, tooSmall))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("15");

        // Capacity == confirmedCount -> automatically FULL
        when(waitingListAllocator.expireAndAllocate(any(Event.class), any()))
                .thenReturn(new WaitingListAllocator.AllocationResult(0, 0, 15L, 0L));
        EventRequest exactCapacity = validRequest(LocalDate.of(2026, 12, 28), "10:00 - 12:00", EventStatus.REGISTRATION_OPEN);
        exactCapacity.setCapacity(15);
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        EventResponse fullResponse = eventService.updateEvent(id, exactCapacity);
        assertThat(fullResponse.getStatus()).isEqualTo(EventStatus.FULL);

        // Increasing capacity of a FULL event reopens it to REGISTRATION_OPEN
        EventRequest expandCapacity = validRequest(LocalDate.of(2026, 12, 28), "10:00 - 12:00", EventStatus.FULL);
        expandCapacity.setCapacity(25);
        EventResponse reopened = eventService.updateEvent(id, expandCapacity);
        assertThat(reopened.getStatus()).isEqualTo(EventStatus.REGISTRATION_OPEN);

        // Completed event (or ended today) cannot be modified
        existing.setDate(LocalDate.of(2026, 12, 25));
        existing.setTimeRange("10:00 – 13:00");
        existing.setStatus(EventStatus.REGISTRATION_OPEN);
        assertThatThrownBy(() -> eventService.updateEvent(id, expandCapacity))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("completed");
    }

    @Test
    void deleteEventShouldRejectWhenAnyRegistrationHistoryExists() {
        UUID id = UUID.randomUUID();
        Event existing = Event.builder().id(id).status(EventStatus.UPCOMING).build();
        when(eventRepository.findByIdForUpdate(id)).thenReturn(Optional.of(existing));

        Registration cancelled = Registration.builder()
                .id(UUID.randomUUID())
                .userId("kc-01")
                .status(RegistrationStatus.CANCELLED)
                .event(existing)
                .build();
        when(registrationRepository.findByEventId(id, PageRequest.of(0, 1)))
                .thenReturn(new PageImpl<>(List.of(cancelled)));

        assertThatThrownBy(() -> eventService.deleteEvent(id))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("registration history");
        verify(eventRepository, never()).delete(any(Event.class));

        when(registrationRepository.findByEventId(id, PageRequest.of(0, 1))).thenReturn(Page.empty());
        eventService.deleteEvent(id);
        verify(favoriteRepository).deleteByEventId(id);
        verify(eventRepository).deleteById(id);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getEventAndGetAllEventsShouldComputeEffectiveStatusSortDeterministicallyAndFilterConsistently() {
        UUID openId = UUID.randomUUID();
        UUID endedId = UUID.randomUUID();

        Event openEvent = Event.builder()
                .id(openId)
                .title("Track Day")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.of(2027, 1, 10))
                .timeRange("09:00 – 16:00")
                .location("Circuit")
                .city("Tunis")
                .capacity(30)
                .featuredModels(List.of("BMW M4"))
                .imageUrl("/img.jpg")
                .description("Circuit driving session with instructors.")
                .createdAt(Instant.now(FIXED_CLOCK))
                .build();

        Event endedTodayEvent = Event.builder()
                .id(endedId)
                .title("Morning Briefing")
                .category(EventCategory.OPEN_DAY)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.of(2026, 12, 25))
                .timeRange("09:00 – 12:00")
                .location("Showroom")
                .city("Tunis")
                .capacity(20)
                .featuredModels(List.of("BMW i7"))
                .imageUrl("/img2.jpg")
                .description("Morning showroom briefing already ended at 12:00 Tunis.")
                .createdAt(Instant.now(FIXED_CLOCK))
                .build();

        when(eventRepository.findById(endedId)).thenReturn(Optional.of(endedTodayEvent));
        when(registrationRepository.countByEventIdAndStatus(endedId, RegistrationStatus.CONFIRMED)).thenReturn(4L);
        assertThat(eventService.getEventById(endedId).getStatus()).isEqualTo(EventStatus.COMPLETED);

        when(eventRepository.findById(openId)).thenReturn(Optional.of(openEvent));
        when(registrationRepository.countByEventIdAndStatus(openId, RegistrationStatus.CONFIRMED)).thenReturn(30L);
        assertThat(eventService.getEventById(openId).getStatus()).isEqualTo(EventStatus.FULL);

        // Status filter uses effective status consistently without writing to DB
        when(eventRepository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of(endedTodayEvent, openEvent));
        PageResponse<EventResponse> completedPage = eventService.getAllEvents(
                null, null, EventStatus.COMPLETED, null, 1, 9
        );
        assertThat(completedPage.getTotal()).isEqualTo(1);
        assertThat(completedPage.getItems().get(0).getId()).isEqualTo(endedId);

        // Deterministic sort check (date ASC, id ASC) on status=null query
        when(eventRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(openEvent), PageRequest.of(0, 9), 1));
        eventService.getAllEvents(null, null, null, null, 1, 9);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(eventRepository).findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("date").getDirection()).isEqualTo(Sort.Direction.ASC);
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.ASC);

        // Pagination validation
        assertThatThrownBy(() -> eventService.getAllEvents(null, null, null, null, 0, 9))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> eventService.getAllEvents(null, null, null, null, 1, 101))
                .isInstanceOf(BusinessException.class);

        UUID missingId = UUID.randomUUID();
        when(eventRepository.findById(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> eventService.getEventById(missingId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
