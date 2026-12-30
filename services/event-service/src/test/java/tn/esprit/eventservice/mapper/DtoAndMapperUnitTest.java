package tn.esprit.eventservice.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import tn.esprit.eventservice.dto.CheckInRequest;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.dto.RegistrationResponse;
import tn.esprit.eventservice.dto.TicketResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.RegistrationStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DtoAndMapperUnitTest {

    private static Validator validator;
    private static ObjectMapper objectMapper;

    private final EventMapper eventMapper = new EventMapper();
    private final RegistrationMapper registrationMapper = new RegistrationMapper();
    private final TicketMapper ticketMapper = new TicketMapper();

    @BeforeAll
    static void setUp() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();

        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    private EventRequest validEventRequest() {
        return EventRequest.builder()
                .title("  BMW Neue Klasse Pavilion  ")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.of(2026, 12, 14))
                .timeRange("17:00 – 21:30")
                .location("BMW Welt Main Atrium")
                .city("Munich")
                .capacity(120)
                .featuredModels(new ArrayList<>(List.of("BMW i7 xDrive60", " BMW i5 M60 xDrive ")))
                .imageUrl("/src/assets/images/bmw_neue_klasse_pavilion_1796241367004.jpg")
                .description("Private architectural evening showcasing BMW electric flagship craftsmanship.")
                .build();
    }

    @Test
    void eventMapperShouldConvertUpdateAndPreserveImmutableFields() {
        EventRequest request = validEventRequest();
        Event entity = eventMapper.toEntity(request);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getCreatedAt()).isNull();
        assertThat(entity.getTitle()).isEqualTo("BMW Neue Klasse Pavilion");
        assertThat(entity.getFeaturedModels()).containsExactly("BMW i7 xDrive60", "BMW i5 M60 xDrive");
        assertThat(entity.getRegistrations()).isNotNull().isEmpty();

        // Simulate managed event with immutable fields and existing registrations
        UUID existingId = UUID.randomUUID();
        Instant existingCreatedAt = Instant.parse("2026-11-10T10:00:00Z");
        Registration existingReg = Registration.builder()
                .id(UUID.randomUUID())
                .userId("kc-user-01")
                .event(entity)
                .build();
        entity.setId(existingId);
        entity.setCreatedAt(existingCreatedAt);
        entity.getRegistrations().add(existingReg);

        EventRequest updateRequest = EventRequest.builder()
                .title("BMW M Night Munich")
                .category(EventCategory.TRACK_EXPERIENCE)
                .status(EventStatus.FULL)
                .date(LocalDate.of(2027, 1, 24))
                .timeRange("18:00 – 22:00")
                .location("Salzburgring")
                .city("Salzburg")
                .capacity(40)
                .featuredModels(List.of("BMW M3 Competition"))
                .imageUrl("/images/m-night.jpg")
                .description("High-precision evening circuit experience led by BMW M instructors.")
                .build();

        eventMapper.updateEntity(entity, updateRequest);

        assertThat(entity.getId()).isEqualTo(existingId);
        assertThat(entity.getCreatedAt()).isEqualTo(existingCreatedAt);
        assertThat(entity.getRegistrations()).containsExactly(existingReg);
        assertThat(entity.getTitle()).isEqualTo("BMW M Night Munich");
        assertThat(entity.getCategory()).isEqualTo(EventCategory.TRACK_EXPERIENCE);
        assertThat(entity.getFeaturedModels()).containsExactly("BMW M3 Competition");

        EventResponse response = eventMapper.toResponse(entity, 1L, null);
        assertThat(response.getId()).isEqualTo(existingId);
        assertThat(response.getRegisteredCount()).isEqualTo(1L);
        assertThat(response.getRegisteredUserIds()).isNotNull().isEmpty();
        assertThat(response.getFeaturedModels()).containsExactly("BMW M3 Competition");
        assertThat(response.getCreatedAt()).isEqualTo(existingCreatedAt);
    }

    @Test
    void registrationAndTicketMappersShouldMapIdsWithoutCircularReferences() {
        UUID eventId = UUID.randomUUID();
        UUID registrationId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        Instant now = Instant.parse("2026-12-01T09:30:00Z");

        Event event = Event.builder().id(eventId).build();
        Registration registration = Registration.builder()
                .id(registrationId)
                .event(event)
                .userId("kc-user-42")
                .registeredAt(now)
                .status(RegistrationStatus.CONFIRMED)
                .build();
        Ticket ticket = Ticket.builder()
                .id(ticketId)
                .registration(registration)
                .ticketCode("BMW-EVT-0001")
                .issuedAt(now)
                .checkInDate(null)
                .used(false)
                .build();

        RegistrationResponse regResponse = registrationMapper.toResponse(registration);
        assertThat(regResponse.getId()).isEqualTo(registrationId);
        assertThat(regResponse.getEventId()).isEqualTo(eventId);
        assertThat(regResponse.getUserId()).isEqualTo("kc-user-42");
        assertThat(regResponse.getStatus()).isEqualTo(RegistrationStatus.CONFIRMED);

        TicketResponse ticketResponse = ticketMapper.toResponse(ticket);
        assertThat(ticketResponse.getId()).isEqualTo(ticketId);
        assertThat(ticketResponse.getRegistrationId()).isEqualTo(registrationId);
        assertThat(ticketResponse.getEventId()).isEqualTo(eventId);
        assertThat(ticketResponse.getTicketCode()).isEqualTo("BMW-EVT-0001");
        assertThat(ticketResponse.getUsed()).isFalse();
        assertThat(ticketResponse.getCheckInDate()).isNull();
    }

    @Test
    void pageResponseShouldUseOneBasedIndexingAndFrontendKeys() throws Exception {
        Page<Event> springPage = new PageImpl<>(List.of(), PageRequest.of(0, 12), 0);
        PageResponse<EventResponse> emptyPage = PageResponse.from(springPage, List.of());

        assertThat(emptyPage.getPage()).isEqualTo(1);
        assertThat(emptyPage.getPageSize()).isEqualTo(12);
        assertThat(emptyPage.getTotal()).isZero();
        assertThat(emptyPage.getTotalPages()).isEqualTo(1);
        assertThat(emptyPage.getItems()).isNotNull().isEmpty();

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(emptyPage));
        assertThat(json.has("items")).isTrue();
        assertThat(json.has("total")).isTrue();
        assertThat(json.has("page")).isTrue();
        assertThat(json.has("pageSize")).isTrue();
        assertThat(json.has("totalPages")).isTrue();
        assertThat(json.get("page").asInt()).isEqualTo(1);
    }

    @Test
    void dtoValidationShouldEnforceFrontendAndEntityConstraints() {
        assertThat(validator.validate(validEventRequest())).isEmpty();
        assertThat(validator.validate(new RegistrationRequest("kc-user-01"))).isEmpty();
        assertThat(validator.validate(new CheckInRequest("BMW-EVT-0001"))).isEmpty();

        EventRequest invalid = EventRequest.builder()
                .title("Hi")
                .category(null)
                .status(null)
                .date(null)
                .timeRange("1")
                .location("AB")
                .city("A")
                .capacity(2)
                .featuredModels(List.of(" "))
                .imageUrl("")
                .description("Too short")
                .build();

        Set<ConstraintViolation<EventRequest>> violations = validator.validate(invalid);
        assertThat(violations).extracting(v -> v.getPropertyPath().toString())
                .contains(
                        "title", "category", "status", "date", "timeRange",
                        "location", "city", "capacity", "imageUrl", "description"
                );
        assertThat(violations.stream()
                .anyMatch(v -> v.getPropertyPath().toString().startsWith("featuredModels")))
                .isTrue();

        assertThat(validator.validate(new RegistrationRequest(" "))).hasSize(1);
        assertThat(validator.validate(new CheckInRequest(""))).hasSize(1);
    }

    @Test
    void jsonSerializationAndDeserializationShouldMatchFrontendContract() throws Exception {
        String payloadJson = """
                {
                  "title": "BMW M Alpine Performance Track Day",
                  "category": "TRACK_EXPERIENCE",
                  "status": "REGISTRATION_OPEN",
                  "date": "2026-12-20",
                  "timeRange": "09:00 – 16:30",
                  "location": "Salzburgring Motorsport Circuit",
                  "city": "Salzburg / Munich",
                  "capacity": 40,
                  "featuredModels": ["BMW M3 Competition", "BMW M4 Competition"],
                  "imageUrl": "/src/assets/images/bmw_track_experience_1796240057205.jpg",
                  "description": "Guided high-precision circuit sessions led by BMW M instructors."
                }
                """;

        EventRequest parsed = objectMapper.readValue(payloadJson, EventRequest.class);
        assertThat(parsed.getDate()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(parsed.getCategory()).isEqualTo(EventCategory.TRACK_EXPERIENCE);
        assertThat(validator.validate(parsed)).isEmpty();

        EventResponse response = eventMapper.toResponse(
                eventMapper.toEntity(parsed), 31L, List.of("usr-cust-01")
        );
        response.setId(UUID.fromString("11111111-2222-3333-4444-555555555555"));
        response.setCreatedAt(Instant.parse("2026-11-15T12:00:00Z"));

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(response));
        assertThat(json.get("id").asText()).isEqualTo("11111111-2222-3333-4444-555555555555");
        assertThat(json.get("date").asText()).isEqualTo("2026-12-20");
        assertThat(json.get("createdAt").asText()).isEqualTo("2026-11-15T12:00:00Z");
        assertThat(json.get("registeredCount").asLong()).isEqualTo(31L);
        assertThat(json.get("registeredUserIds").get(0).asText()).isEqualTo("usr-cust-01");
        assertThat(json.get("featuredModels")).hasSize(2);

        ErrorResponse simpleError = ErrorResponse.builder()
                .status(404).code("NOT_FOUND").message("Event not found").build();
        JsonNode simpleErrorJson = objectMapper.readTree(objectMapper.writeValueAsString(simpleError));
        assertThat(simpleErrorJson.has("details")).isFalse();

        ErrorResponse detailedError = ErrorResponse.builder()
                .status(400)
                .code("VALIDATION_ERROR")
                .message("Invalid payload")
                .details(Map.of("title", List.of("Event title is required")))
                .build();
        JsonNode detailedErrorJson = objectMapper.readTree(objectMapper.writeValueAsString(detailedError));
        assertThat(detailedErrorJson.get("details").get("title").get(0).asText())
                .isEqualTo("Event title is required");
    }
}
