package tn.esprit.eventservice.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;
import tn.esprit.eventservice.dto.FavoriteCountResponse;
import tn.esprit.eventservice.dto.FavoriteResponse;
import tn.esprit.eventservice.dto.FavoriteStatusResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Favorite;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.mapper.EventMapper;
import tn.esprit.eventservice.mapper.FavoriteMapper;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.FavoriteRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FavoriteServiceImplTest {

    private static final ZoneId TUNIS_ZONE = ZoneId.of("Africa/Tunis");
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-26T13:00:00Z"), TUNIS_ZONE);

    @Mock
    private EventRepository eventRepository;
    @Mock
    private FavoriteRepository favoriteRepository;
    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private WaitingListRepository waitingListRepository;
    @Mock
    private TransactionTemplate transactionTemplate;

    private FavoriteServiceImpl favoriteService;

    @BeforeEach
    void setUp() {
        WaitingListAllocator allocator = new WaitingListAllocator(
                eventRepository, registrationRepository, waitingListRepository, transactionTemplate, event -> {}
        );
        allocator.setClock(FIXED_CLOCK);

        favoriteService = new FavoriteServiceImpl(
                eventRepository,
                favoriteRepository,
                registrationRepository,
                waitingListRepository,
                allocator,
                new EventMapper(),
                new FavoriteMapper()
        );
    }

    private Event buildEvent(UUID id, String title, EventCategory category, EventStatus status, LocalDate date, String city) {
        return Event.builder()
                .id(id)
                .title(title)
                .category(category)
                .status(status)
                .date(date)
                .timeRange("10:00 – 18:00")
                .location("BMW Center")
                .city(city)
                .capacity(20)
                .featuredModels(List.of("BMW i7"))
                .imageUrl("/img.jpg")
                .description("Event description for favorite service tests.")
                .build();
    }

    @Test
    void addFavoriteShouldBeIdempotentAllowActiveAndPostponedAndRejectCancelledOrCompleted() {
        UUID eventId = UUID.randomUUID();
        Event postponed = buildEvent(eventId, "Postponed Expo", EventCategory.EXHIBITION, EventStatus.POSTPONED, LocalDate.of(2027, 1, 10), "Munich");
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(postponed));
        when(favoriteRepository.findByEventIdAndUserId(eventId, "usr-1")).thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.CONFIRMED)).thenReturn(0L);
        when(registrationRepository.findByEventIdAndUserId(eventId, "usr-1")).thenReturn(Optional.empty());
        when(favoriteRepository.saveAndFlush(any(Favorite.class))).thenAnswer(inv -> {
            Favorite f = inv.getArgument(0);
            f.setId(UUID.randomUUID());
            return f;
        });

        IFavoriteService.AddFavoriteResult created = favoriteService.addFavorite(eventId, "usr-1");
        assertThat(created.created()).isTrue();
        assertThat(created.response().getEvent().getStatus()).isEqualTo(EventStatus.POSTPONED);

        // Idempotent second call
        Favorite existing = Favorite.builder().id(created.response().getId()).event(postponed).userId("usr-1").createdAt(Instant.now(FIXED_CLOCK)).build();
        when(favoriteRepository.findByEventIdAndUserId(eventId, "usr-1")).thenReturn(Optional.of(existing));
        IFavoriteService.AddFavoriteResult duplicate = favoriteService.addFavorite(eventId, "usr-1");
        assertThat(duplicate.created()).isFalse();
        assertThat(duplicate.response().getId()).isEqualTo(existing.getId());

        // Reject NEW favorite for CANCELLED
        UUID cancelledId = UUID.randomUUID();
        when(eventRepository.findByIdForUpdate(cancelledId)).thenReturn(Optional.of(
                buildEvent(cancelledId, "Cancelled", EventCategory.EXHIBITION, EventStatus.CANCELLED, LocalDate.of(2027, 1, 10), "Munich")
        ));
        when(favoriteRepository.findByEventIdAndUserId(cancelledId, "usr-1")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> favoriteService.addFavorite(cancelledId, "usr-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cancelled");

        // Reject NEW favorite for past/COMPLETED
        UUID pastId = UUID.randomUUID();
        when(eventRepository.findByIdForUpdate(pastId)).thenReturn(Optional.of(
                buildEvent(pastId, "Past Event", EventCategory.OPEN_DAY, EventStatus.REGISTRATION_OPEN, LocalDate.of(2026, 12, 20), "Tunis")
        ));
        when(favoriteRepository.findByEventIdAndUserId(pastId, "usr-1")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> favoriteService.addFavorite(pastId, "usr-1"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("completed");
    }

    @Test
    void removeFavoriteShouldBeIdempotentAndThrowIfEventMissing() {
        UUID eventId = UUID.randomUUID();
        when(eventRepository.findByIdForUpdate(eventId)).thenReturn(Optional.of(
                buildEvent(eventId, "Expo", EventCategory.EXHIBITION, EventStatus.UPCOMING, LocalDate.of(2027, 1, 10), "Munich")
        ));
        when(favoriteRepository.findByEventIdAndUserId(eventId, "usr-1")).thenReturn(Optional.empty());

        favoriteService.removeFavorite(eventId, "usr-1");
        verify(favoriteRepository, never()).delete(any(Favorite.class));

        UUID missingId = UUID.randomUUID();
        when(eventRepository.findByIdForUpdate(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> favoriteService.removeFavorite(missingId, "usr-1"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getMyFavoritesShouldFilterSortPaginateAndUseBatchQueries() {
        Event e1 = buildEvent(UUID.randomUUID(), "Munich Expo", EventCategory.EXHIBITION, EventStatus.REGISTRATION_OPEN, LocalDate.of(2027, 3, 1), "Munich");
        Event e2 = buildEvent(UUID.randomUUID(), "Tunis Track Day", EventCategory.TRACK_EXPERIENCE, EventStatus.CANCELLED, LocalDate.of(2027, 2, 1), "Tunis");

        Favorite f1 = Favorite.builder().id(UUID.randomUUID()).event(e1).userId("usr-1").createdAt(Instant.parse("2026-12-20T10:00:00Z")).build();
        Favorite f2 = Favorite.builder().id(UUID.randomUUID()).event(e2).userId("usr-1").createdAt(Instant.parse("2026-12-22T10:00:00Z")).build();

        when(favoriteRepository.findAllByUserIdWithEventAndModels("usr-1")).thenReturn(List.of(f1, f2));
        when(registrationRepository.countConfirmedByEventIds(any())).thenReturn(List.of());
        when(waitingListRepository.countActiveOffersByEventIds(any(), any())).thenReturn(List.of());
        when(registrationRepository.findConfirmedEventIdsByUserIdAndEventIds(any(), any())).thenReturn(List.of(e1.getId()));

        // Default sort: newest createdAt first (f2 then f1)
        PageResponse<FavoriteResponse> all = favoriteService.getMyFavorites("usr-1", null, null, null, "createdAt", 1, 9);
        assertThat(all.getTotal()).isEqualTo(2);
        assertThat(all.getItems().get(0).getEvent().getId()).isEqualTo(e2.getId());
        assertThat(all.getItems().get(0).getEvent().getStatus()).isEqualTo(EventStatus.CANCELLED);
        assertThat(all.getItems().get(1).getEvent().getRegisteredUserIds()).containsExactly("usr-1");

        // Sort by eventDate ascending (e2 then e1) + filter by category
        PageResponse<FavoriteResponse> filtered = favoriteService.getMyFavorites("usr-1", "munich", EventCategory.EXHIBITION, EventStatus.REGISTRATION_OPEN, "eventDate", 1, 9);
        assertThat(filtered.getTotal()).isEqualTo(1);
        assertThat(filtered.getItems().get(0).getEvent().getId()).isEqualTo(e1.getId());

        // Invalid sortBy rejected
        assertThatThrownBy(() -> favoriteService.getMyFavorites("usr-1", null, null, null, "invalid", 1, 9))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void statusCountAndIdsEndpointsShouldEnforceExistenceAndIsolation() {
        UUID eventId = UUID.randomUUID();
        when(eventRepository.existsById(eventId)).thenReturn(true);
        when(favoriteRepository.findByEventIdAndUserId(eventId, "usr-1")).thenReturn(Optional.empty());
        when(favoriteRepository.countByEventId(eventId)).thenReturn(7L);
        when(favoriteRepository.findEventIdsByUserId("usr-1")).thenReturn(List.of(eventId));

        FavoriteStatusResponse status = favoriteService.getFavoriteStatus(eventId, "usr-1");
        assertThat(status.isFavorited()).isFalse();
        assertThat(status.getFavoriteId()).isNull();

        FavoriteCountResponse count = favoriteService.getFavoriteCount(eventId);
        assertThat(count.getCount()).isEqualTo(7L);

        assertThat(favoriteService.getMyFavoriteEventIds("usr-1")).containsExactly(eventId);
    }
}
