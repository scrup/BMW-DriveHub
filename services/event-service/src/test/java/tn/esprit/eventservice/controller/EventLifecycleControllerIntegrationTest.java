package tn.esprit.eventservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.CheckInRequest;
import tn.esprit.eventservice.dto.EventLifecycleRequest;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.dto.RescheduleEventRequest;
import tn.esprit.eventservice.dto.WaitingListRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.WaitingListEntry;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.WaitingListStatus;
import tn.esprit.eventservice.repository.EventHistoryRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;
import tn.esprit.eventservice.repository.WaitingListRepository;
import tn.esprit.eventservice.service.WaitingListAllocator;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static tn.esprit.eventservice.controller.EventTestTokens.admin;
import static tn.esprit.eventservice.controller.EventTestTokens.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "event.waiting-list.scheduler-enabled=false")
@AutoConfigureMockMvc
class EventLifecycleControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private EventRepository eventRepository;
    @Autowired
    private RegistrationRepository registrationRepository;
    @Autowired
    private TicketRepository ticketRepository;
    @Autowired
    private WaitingListRepository waitingListRepository;
    @Autowired
    private EventHistoryRepository eventHistoryRepository;
    @Autowired
    private WaitingListAllocator waitingListAllocator;

    private Event createOpenEvent(int capacity, LocalDate date) {
        return eventRepository.saveAndFlush(Event.builder()
                .title("BMW Lifecycle Integration Event")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(date)
                .timeRange("10:00 – 18:00")
                .location("BMW Welt")
                .city("Munich")
                .capacity(capacity)
                .featuredModels(new ArrayList<>(List.of("BMW i7")))
                .imageUrl("/images/expo.jpg")
                .description("Event used for postpone, reschedule, cancel and history integration tests.")
                .build());
    }

    @Test
    @Transactional
    void shouldPostponeSuspendSchedulerPreserveRegistrationsRescheduleAndUpdatePdf() throws Exception {
        LocalDate initialDate = LocalDate.now().plusDays(15);
        LocalDate newDate = LocalDate.now().plusDays(45);
        Event event = createOpenEvent(5, initialDate);
        UUID eventId = event.getId();

        // Fill capacity (5 confirmed) and add 2 users to waiting list
        for (int i = 1; i <= 5; i++) {
            mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("u-" + i))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new RegistrationRequest("u-" + i))))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/v1/events/{eventId}/waiting-list", eventId)
                        .with(customer("w-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WaitingListRequest("w-1"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/events/{eventId}/waiting-list", eventId)
                        .with(customer("w-2"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WaitingListRequest("w-2"))))
                .andExpect(status().isCreated());

        // Cancel u-1 so w-1 gets OFFERED
        mockMvc.perform(post("/api/v1/events/{id}/unregister", eventId)
                        .with(customer("u-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("u-1"))))
                .andExpect(status().isOk());
        assertThat(waitingListRepository.findByEventIdAndUserId(eventId, "w-1").orElseThrow().getStatus())
                .isEqualTo(WaitingListStatus.OFFERED);

        // Impact before postpone
        mockMvc.perform(get("/api/v1/events/{eventId}/impact", eventId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmedRegistrations").value(4))
                .andExpect(jsonPath("$.activeTickets").value(4))
                .andExpect(jsonPath("$.waitingEntries").value(1))
                .andExpect(jsonPath("$.offeredEntries").value(1));

        // Capture w-1's joinedAt priority and u-2's ticket
        var w1JoinedAt = waitingListRepository.findByEventIdAndUserId(eventId, "w-1").orElseThrow().getJoinedAt();
        MvcResult u2TicketRes = mockMvc.perform(get("/api/v1/events/{eventId}/tickets/me", eventId).with(customer("u-2")))
                .andExpect(status().isOk()).andReturn();
        JsonNode u2Ticket = objectMapper.readTree(u2TicketRes.getResponse().getContentAsString());
        UUID u2TicketId = UUID.fromString(u2Ticket.get("id").asText());
        String u2Code = u2Ticket.get("ticketCode").asText();

        // Postpone event
        mockMvc.perform(post("/api/v1/events/{eventId}/postpone", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EventLifecycleRequest("Venue maintenance", "admin-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("POSTPONED"))
                .andExpect(jsonPath("$.postponementReason").value("Venue maintenance"));

        // w-1 returned to WAITING preserving original joinedAt
        WaitingListEntry w1AfterPostpone = waitingListRepository.findByEventIdAndUserId(eventId, "w-1").orElseThrow();
        assertThat(w1AfterPostpone.getStatus()).isEqualTo(WaitingListStatus.WAITING);
        assertThat(w1AfterPostpone.getJoinedAt()).isEqualTo(w1JoinedAt);

        // Direct registration, waiting list join, and check-in are suspended
        mockMvc.perform(post("/api/v1/events/{id}/register", eventId)
                        .with(customer("new-user"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("new-user"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_POSTPONED"));

        mockMvc.perform(post("/api/v1/events/{eventId}/waiting-list", eventId)
                        .with(customer("w-3"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WaitingListRequest("w-3"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_POSTPONED"));

        mockMvc.perform(post("/api/v1/events/{eventId}/check-in", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CheckInRequest(u2Code))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_POSTPONED"));

        // Plain CRUD cannot bypass reschedule to reopen POSTPONED event
        EventRequest bypass = EventRequest.builder()
                .title("Bypass Attempt")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(newDate)
                .timeRange("10:00 – 18:00")
                .location("BMW Welt")
                .city("Munich")
                .capacity(5)
                .featuredModels(List.of("BMW i7"))
                .imageUrl("/images/expo.jpg")
                .description("Attempt to bypass reschedule endpoint via PUT.")
                .build();
        mockMvc.perform(put("/api/v1/events/{id}", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bypass)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        // Scheduler/allocator does not allocate while POSTPONED
        assertThat(waitingListAllocator.expireAndAllocate(
                eventRepository.findById(eventId).orElseThrow(),
                waitingListAllocator.currentDateTime()
        ).offeredCount()).isZero();

        // Reschedule relaunches FIFO allocation -> w-1 gets OFFERED again, status becomes FULL (4 confirmed + 1 offered)
        mockMvc.perform(post("/api/v1/events/{eventId}/reschedule", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RescheduleEventRequest.builder()
                                .newDate(newDate)
                                .newTimeRange("11:00 - 19:00")
                                .reason("New date confirmed")
                                .performedBy("admin-1")
                                .targetStatus(EventStatus.REGISTRATION_OPEN)
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(newDate.toString()))
                .andExpect(jsonPath("$.timeRange").value("11:00 – 19:00"))
                .andExpect(jsonPath("$.status").value("FULL"));

        assertThat(waitingListRepository.findByEventIdAndUserId(eventId, "w-1").orElseThrow().getStatus())
                .isEqualTo(WaitingListStatus.OFFERED);

        // Ticket PDF reflects the new rescheduled date
        MvcResult pdfResult = mockMvc.perform(get("/api/v1/tickets/{ticketId}/pdf", u2TicketId).with(customer("u-2")))
                .andExpect(status().isOk()).andReturn();
        try (PdfReader reader = new PdfReader(pdfResult.getResponse().getContentAsByteArray())) {
            String text = new PdfTextExtractor(reader).getTextFromPage(1);
            assertThat(text).contains(newDate.toString());
            assertThat(text).contains("11:00");
        }

        // Cancel event -> cancels remaining registrations, invalidates tickets, cancels waiting list, logs history
        mockMvc.perform(post("/api/v1/events/{eventId}/cancel", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EventLifecycleRequest("Force majeure", "admin-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.registeredCount").value(0));

        mockMvc.perform(get("/api/v1/events/{eventId}/tickets/me", eventId).with(customer("u-2")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REGISTRATION_CANCELLED"));

        mockMvc.perform(post("/api/v1/events/{eventId}/check-in", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CheckInRequest(u2Code))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_CANCELLED"));

        // History contains all 3 actions (CANCELLED, RESCHEDULED, POSTPONED)
        mockMvc.perform(get("/api/v1/events/{eventId}/history", eventId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].action").value("CANCELLED"))
                .andExpect(jsonPath("$[1].action").value("RESCHEDULED"))
                .andExpect(jsonPath("$[1].previousDate").value(initialDate.toString()))
                .andExpect(jsonPath("$[1].newDate").value(newDate.toString()))
                .andExpect(jsonPath("$[2].action").value("POSTPONED"));

        // Cannot reopen or reschedule a CANCELLED event
        mockMvc.perform(post("/api/v1/events/{eventId}/reschedule", eventId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RescheduleEventRequest.builder()
                                .newDate(newDate.plusDays(10))
                                .newTimeRange("10:00 - 16:00")
                                .reason("Attempt reopen")
                                .performedBy("admin-1")
                                .build())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_CANCELLED"));
    }

    @Test
    void openApiDocsShouldExposeAllFiveLifecycleEndpoints() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode paths = objectMapper.readTree(result.getResponse().getContentAsString()).get("paths");
        assertThat(paths.get("/api/v1/events/{eventId}/cancel").has("post")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/postpone").has("post")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/reschedule").has("post")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/history").has("get")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/impact").has("get")).isTrue();
    }
}
