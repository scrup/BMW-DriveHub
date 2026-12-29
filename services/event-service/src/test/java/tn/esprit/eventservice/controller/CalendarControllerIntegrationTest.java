package tn.esprit.eventservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.CalendarConflictRequest;
import tn.esprit.eventservice.dto.EventLifecycleRequest;
import tn.esprit.eventservice.dto.RegistrationRequest;
import tn.esprit.eventservice.dto.RescheduleEventRequest;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.repository.EventRepository;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static tn.esprit.eventservice.controller.EventTestTokens.admin;
import static tn.esprit.eventservice.controller.EventTestTokens.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "event.waiting-list.scheduler-enabled=false")
@AutoConfigureMockMvc
class CalendarControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private EventRepository eventRepository;

    private Event saveEvent(String title, EventCategory cat, EventStatus status, LocalDate date, String timeRange, String city, String location) {
        return eventRepository.saveAndFlush(Event.builder()
                .title(title)
                .category(cat)
                .status(status)
                .date(date)
                .timeRange(timeRange)
                .city(city)
                .location(location)
                .capacity(20)
                .featuredModels(new ArrayList<>(List.of("BMW i7")))
                .imageUrl("/images/expo.jpg")
                .description("Calendar integration test event.")
                .build());
    }

    @Test
    @Transactional
    void shouldQueryCalendarExportIcsReflectRescheduleAndDetectConflicts() throws Exception {
        LocalDate baseDate = LocalDate.now().plusDays(20);
        Event open = saveEvent("BMW Expo Tunis", EventCategory.EXHIBITION, EventStatus.REGISTRATION_OPEN, baseDate, "10:00 – 13:00", "Tunis", "Lac 2 Showroom");
        Event cancelled = saveEvent("Cancelled Night", EventCategory.OPEN_DAY, EventStatus.CANCELLED, baseDate.plusDays(1), "14:00 – 16:00", "Tunis", "Lac 2 Showroom");
        Event postponed = saveEvent("Postponed Track Day", EventCategory.TRACK_EXPERIENCE, EventStatus.POSTPONED, baseDate.plusDays(2), "09:00 – 17:00", "Sousse", "Circuit");

        // Register usr-cal-1 on open
        mockMvc.perform(post("/api/v1/events/{id}/register", open.getId())
                        .with(customer("usr-cal-1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest("usr-cal-1"))))
                .andExpect(status().isOk());

        // Calendar ALL returns all 3 events with ISO-8601 offset & caller flags
        mockMvc.perform(get("/api/v1/events/calendar")
                        .with(customer("usr-cal-1"))
                        .param("startDate", baseDate.toString())
                        .param("endDate", baseDate.plusDays(5).toString())
                        .param("scope", "ALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(open.getId().toString()))
                .andExpect(jsonPath("$[0].isRegistered").value(true))
                .andExpect(jsonPath("$[0].isFavorite").value(false))
                .andExpect(jsonPath("$[0].availableSpots").value(19));

        // Scope REGISTERED returns only open
        mockMvc.perform(get("/api/v1/events/calendar")
                        .with(customer("usr-cal-1"))
                        .param("startDate", baseDate.toString())
                        .param("endDate", baseDate.plusDays(5).toString())
                        .param("scope", "REGISTERED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(open.getId().toString()));

        // Multi-event ICS export excludes CANCELLED & POSTPONED and contains no personal userId
        MvcResult multiIcs = mockMvc.perform(get("/api/v1/calendar/export.ics")
                        .with(admin())
                        .param("startDate", baseDate.toString())
                        .param("endDate", baseDate.plusDays(5).toString())
                        .param("scope", "ALL"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsString("text/calendar")))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andReturn();
        String multiContent = new String(multiIcs.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(multiContent).contains("UID:event-" + open.getId() + "@bmw-drivehub");
        assertThat(multiContent).doesNotContain(cancelled.getId().toString());
        assertThat(multiContent).doesNotContain(postponed.getId().toString());
        assertThat(multiContent).doesNotContain("usr-cal-1");

        // Single ICS export for CANCELLED has STATUS:CANCELLED; for POSTPONED returns 409
        MvcResult cancelledIcs = mockMvc.perform(get("/api/v1/events/{eventId}/calendar.ics", cancelled.getId()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(new String(cancelledIcs.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8))
                .contains("STATUS:CANCELLED");

        mockMvc.perform(get("/api/v1/events/{eventId}/calendar.ics", postponed.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_POSTPONED"));

        // Reschedule postponed event -> single ICS reflects new date and SEQUENCE:1
        LocalDate newDate = baseDate.plusDays(10);
        mockMvc.perform(post("/api/v1/events/{eventId}/reschedule", postponed.getId())
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RescheduleEventRequest.builder()
                                .newDate(newDate)
                                .newTimeRange("10:00 - 15:00")
                                .reason("New circuit date")
                                .performedBy("admin-1")
                                .build())))
                .andExpect(status().isOk());

        MvcResult rescheduledIcs = mockMvc.perform(get("/api/v1/events/{eventId}/calendar.ics", postponed.getId()))
                .andExpect(status().isOk())
                .andReturn();
        String resIcsText = new String(rescheduledIcs.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(resIcsText).contains("SEQUENCE:1");
        assertThat(resIcsText).contains("DTSTART:" + newDate.toString().replace("-", "") + "T090000Z"); // 10:00 Tunis = 09:00 UTC

        // Conflict detection on open event
        mockMvc.perform(post("/api/v1/events/calendar/conflicts")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(CalendarConflictRequest.builder()
                                .date(baseDate)
                                .timeRange("12:00 - 15:00")
                                .city("tunis")
                                .location("lac 2  showroom")
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasConflicts").value(true))
                .andExpect(jsonPath("$.conflictCount").value(1))
                .andExpect(jsonPath("$.conflicts[0].id").value(open.getId().toString()));

        // Excluding open event returns no conflict
        mockMvc.perform(post("/api/v1/events/calendar/conflicts")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(CalendarConflictRequest.builder()
                                .date(baseDate)
                                .timeRange("12:00 - 15:00")
                                .city("Tunis")
                                .location("Lac 2 Showroom")
                                .excludeEventId(open.getId())
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasConflicts").value(false));

        // Ensure cancelling open removes it from conflicts
        mockMvc.perform(post("/api/v1/events/{eventId}/cancel", open.getId())
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new EventLifecycleRequest("Cancelled", "admin-1"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/events/calendar/conflicts")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(CalendarConflictRequest.builder()
                                .date(baseDate)
                                .timeRange("12:00 - 15:00")
                                .city("Tunis")
                                .location("Lac 2 Showroom")
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasConflicts").value(false));
    }

    @Test
    void openApiDocsShouldExposeAllFourCalendarEndpoints() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode paths = objectMapper.readTree(result.getResponse().getContentAsString()).get("paths");
        assertThat(paths.get("/api/v1/events/calendar").has("get")).isTrue();
        assertThat(paths.get("/api/v1/events/{eventId}/calendar.ics").has("get")).isTrue();
        assertThat(paths.get("/api/v1/calendar/export.ics").has("get")).isTrue();
        assertThat(paths.get("/api/v1/events/calendar/conflicts").has("post")).isTrue();
    }
}
