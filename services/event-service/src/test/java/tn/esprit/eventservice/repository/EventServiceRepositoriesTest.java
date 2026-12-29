package tn.esprit.eventservice.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EventServiceRepositoriesTest {

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private EntityManager entityManager;

    private Event buildEvent(
            String title,
            EventCategory category,
            EventStatus status,
            LocalDate date,
            String location,
            String city,
            int capacity
    ) {
        return Event.builder()
                .title(title)
                .category(category)
                .status(status)
                .date(date)
                .timeRange("17:00 – 21:00")
                .location(location)
                .city(city)
                .capacity(capacity)
                .featuredModels(List.of("BMW M3 Competition"))
                .imageUrl("/images/test-event.jpg")
                .description("Test event description for repository verification.")
                .build();
    }

    @Test
    void entitiesShouldRespectEqualsAndHashCodeContractWithNullIdsAndHibernateProxies() {
        Event transientA = buildEvent(
                "Event A", EventCategory.EXHIBITION, EventStatus.UPCOMING,
                LocalDate.of(2027, 2, 1), "Atrium A", "Munich", 50
        );
        Event transientB = buildEvent(
                "Event B", EventCategory.OPEN_DAY, EventStatus.UPCOMING,
                LocalDate.of(2027, 2, 2), "Atrium B", "Berlin", 60
        );

        assertThat(transientA).isNotEqualTo(transientB);
        assertThat(transientA).isEqualTo(transientA);

        int hashBeforePersist = transientA.hashCode();
        Event saved = eventRepository.saveAndFlush(transientA);
        int hashAfterPersist = saved.hashCode();
        UUID savedId = saved.getId();

        assertThat(savedId).isNotNull();
        assertThat(hashAfterPersist).isEqualTo(hashBeforePersist);

        entityManager.clear();
        Event proxy = entityManager.getReference(Event.class, savedId);
        Event detachedSameId = Event.builder().id(savedId).build();

        assertThat(proxy).isEqualTo(detachedSameId);
        assertThat(detachedSameId).isEqualTo(proxy);
        assertThat(proxy.hashCode()).isEqualTo(detachedSameId.hashCode());
    }

    @Test
    void eventRepositoryShouldSupportDerivedQueriesSpecificationsAndPessimisticLock() {
        LocalDate targetDate = LocalDate.of(2027, 5, 10);
        LocalDate otherDate = LocalDate.of(2027, 6, 15);

        Event expoMunich = eventRepository.saveAndFlush(buildEvent(
                "BMW Neue Klasse Pavilion", EventCategory.EXHIBITION, EventStatus.REGISTRATION_OPEN,
                targetDate, "BMW Welt Atrium", "Munich", 120
        ));
        Event trackSalzburg = eventRepository.saveAndFlush(buildEvent(
                "M Performance Circuit Day", EventCategory.TRACK_EXPERIENCE, EventStatus.FULL,
                otherDate, "Salzburgring", "Salzburg", 40
        ));

        assertThat(eventRepository.findByDate(targetDate)).extracting(Event::getId).contains(expoMunich.getId());
        assertThat(eventRepository.findByCategory(EventCategory.TRACK_EXPERIENCE)).extracting(Event::getId).contains(trackSalzburg.getId());
        assertThat(eventRepository.findByStatus(EventStatus.FULL)).extracting(Event::getId).contains(trackSalzburg.getId());
        assertThat(eventRepository.countByCategory(EventCategory.EXHIBITION)).isGreaterThanOrEqualTo(1);
        assertThat(eventRepository.countByStatus(EventStatus.REGISTRATION_OPEN)).isGreaterThanOrEqualTo(1);

        Page<Event> searchByCity = eventRepository.findAll(
                EventSpecifications.withFilters(
                        EventCategory.EXHIBITION, EventStatus.REGISTRATION_OPEN, targetDate, "munich"
                ),
                PageRequest.of(0, 10)
        );
        assertThat(searchByCity.getContent()).extracting(Event::getId).containsExactly(expoMunich.getId());

        Page<Event> searchByLocation = eventRepository.findAll(
                EventSpecifications.withFilters(null, null, null, "SALZBURGRING"),
                PageRequest.of(0, 10)
        );
        assertThat(searchByLocation.getContent()).extracting(Event::getId).containsExactly(trackSalzburg.getId());

        Page<Event> searchByTitle = eventRepository.findAll(
                EventSpecifications.withFilters(null, null, null, "neue klasse"),
                PageRequest.of(0, 10)
        );
        assertThat(searchByTitle.getContent()).extracting(Event::getId).containsExactly(expoMunich.getId());

        Optional<Event> locked = eventRepository.findByIdForUpdate(expoMunich.getId());
        assertThat(locked).isPresent();
        assertThat(locked.get().getId()).isEqualTo(expoMunich.getId());
    }

    @Test
    void registrationRepositoryShouldSupportLookupsCountsPaginationAndConfirmedUserIds() {
        Event event = eventRepository.saveAndFlush(buildEvent(
                "Frankfurt Open Doors", EventCategory.OPEN_DAY, EventStatus.REGISTRATION_OPEN,
                LocalDate.of(2027, 7, 20), "Frankfurt Center", "Frankfurt", 100
        ));

        Registration confirmed1 = registrationRepository.saveAndFlush(Registration.builder()
                .userId("kc-user-001")
                .status(RegistrationStatus.CONFIRMED)
                .event(event)
                .build());
        Registration confirmed2 = registrationRepository.saveAndFlush(Registration.builder()
                .userId("kc-user-002")
                .status(RegistrationStatus.CONFIRMED)
                .event(event)
                .build());
        registrationRepository.saveAndFlush(Registration.builder()
                .userId("kc-user-003")
                .status(RegistrationStatus.CANCELLED)
                .event(event)
                .build());

        assertThat(registrationRepository.findByEventId(event.getId())).hasSize(3);
        assertThat(registrationRepository.findByEventId(event.getId(), PageRequest.of(0, 2)).getTotalElements()).isEqualTo(3);
        assertThat(registrationRepository.findByUserId("kc-user-001")).extracting(Registration::getId).containsExactly(confirmed1.getId());
        assertThat(registrationRepository.findByEventIdAndUserId(event.getId(), "kc-user-002")).contains(confirmed2);
        assertThat(registrationRepository.existsByEventIdAndUserId(event.getId(), "kc-user-001")).isTrue();
        assertThat(registrationRepository.existsByEventIdAndUserId(event.getId(), "kc-missing")).isFalse();
        assertThat(registrationRepository.findByEventIdAndStatus(event.getId(), RegistrationStatus.CONFIRMED)).hasSize(2);
        assertThat(registrationRepository.findByEventIdAndStatus(event.getId(), RegistrationStatus.CONFIRMED, PageRequest.of(0, 1)).getTotalElements()).isEqualTo(2);
        assertThat(registrationRepository.countByEventIdAndStatus(event.getId(), RegistrationStatus.CONFIRMED)).isEqualTo(2);
        assertThat(registrationRepository.countByEventIdAndStatus(event.getId(), RegistrationStatus.CANCELLED)).isEqualTo(1);
        assertThat(registrationRepository.findConfirmedUserIdsByEventId(event.getId()))
                .containsExactlyInAnyOrder("kc-user-001", "kc-user-002");
    }

    @Test
    void ticketRepositoryShouldSupportLookupsExistsCountsAndPessimisticLock() {
        Event event = eventRepository.saveAndFlush(buildEvent(
                "Automotive Meetup Night", EventCategory.AUTOMOTIVE_MEETUP, EventStatus.REGISTRATION_OPEN,
                LocalDate.of(2027, 8, 5), "Stuttgart Hub", "Stuttgart", 80
        ));

        Registration reg1 = registrationRepository.saveAndFlush(Registration.builder()
                .userId("kc-ticket-001")
                .status(RegistrationStatus.CONFIRMED)
                .event(event)
                .build());
        Registration reg2 = registrationRepository.saveAndFlush(Registration.builder()
                .userId("kc-ticket-002")
                .status(RegistrationStatus.CONFIRMED)
                .event(event)
                .build());

        Ticket usedTicket = ticketRepository.saveAndFlush(Ticket.builder()
                .ticketCode("EVT-TEST-USED-001")
                .used(true)
                .checkInDate(Instant.now())
                .registration(reg1)
                .build());
        Ticket unusedTicket = ticketRepository.saveAndFlush(Ticket.builder()
                .ticketCode("EVT-TEST-OPEN-002")
                .used(false)
                .registration(reg2)
                .build());

        assertThat(ticketRepository.findByTicketCode("EVT-TEST-USED-001")).contains(usedTicket);
        assertThat(ticketRepository.findByRegistrationId(reg2.getId())).contains(unusedTicket);
        assertThat(ticketRepository.existsByRegistrationId(reg1.getId())).isTrue();
        assertThat(ticketRepository.existsByTicketCode("EVT-TEST-OPEN-002")).isTrue();
        assertThat(ticketRepository.existsByTicketCode("EVT-UNKNOWN")).isFalse();
        assertThat(ticketRepository.findByRegistrationEventId(event.getId()))
                .extracting(Ticket::getTicketCode)
                .containsExactlyInAnyOrder("EVT-TEST-USED-001", "EVT-TEST-OPEN-002");
        assertThat(ticketRepository.countByRegistrationEventIdAndUsedTrue(event.getId())).isEqualTo(1);

        Optional<Ticket> locked = ticketRepository.findByTicketCodeForUpdate("EVT-TEST-OPEN-002");
        assertThat(locked).isPresent();
        assertThat(locked.get().getId()).isEqualTo(unusedTicket.getId());
    }
}
