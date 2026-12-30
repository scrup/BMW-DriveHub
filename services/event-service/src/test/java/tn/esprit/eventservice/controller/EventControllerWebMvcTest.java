package tn.esprit.eventservice.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.GlobalExceptionHandler;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.service.IEventService;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static tn.esprit.eventservice.controller.EventTestTokens.admin;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EventController.class)
@Import({GlobalExceptionHandler.class, tn.esprit.eventservice.config.EventSecurityConfig.class})
class EventControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private IEventService eventService;

    private EventRequest validRequest() {
        return EventRequest.builder()
                .title("BMW Neue Klasse Pavilion")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.of(2027, 2, 14))
                .timeRange("17:00 – 21:30")
                .location("BMW Welt Atrium")
                .city("Munich")
                .capacity(120)
                .featuredModels(List.of("BMW i7 xDrive60"))
                .imageUrl("/images/pavilion.jpg")
                .description("Private architectural evening showcasing BMW electric craftsmanship.")
                .build();
    }

    private EventResponse sampleResponse(UUID id) {
        return EventResponse.builder()
                .id(id)
                .title("BMW Neue Klasse Pavilion")
                .category(EventCategory.EXHIBITION)
                .status(EventStatus.REGISTRATION_OPEN)
                .date(LocalDate.of(2027, 2, 14))
                .timeRange("17:00 – 21:30")
                .location("BMW Welt Atrium")
                .city("Munich")
                .capacity(120)
                .registeredCount(0)
                .registeredUserIds(List.of())
                .featuredModels(List.of("BMW i7 xDrive60"))
                .imageUrl("/images/pavilion.jpg")
                .description("Private architectural evening showcasing BMW electric craftsmanship.")
                .createdAt(Instant.parse("2026-12-25T10:00:00Z"))
                .build();
    }

    @Test
    void shouldCreateGetListUpdateAndDeleteEvents() throws Exception {
        UUID id = UUID.randomUUID();
        EventRequest request = validRequest();
        EventResponse response = sampleResponse(id);

        when(eventService.createEvent(any(EventRequest.class))).thenReturn(response);
        when(eventService.getEventById(id)).thenReturn(response);
        when(eventService.updateEvent(eq(id), any(EventRequest.class))).thenReturn(response);
        doNothing().when(eventService).deleteEvent(id);
        when(eventService.getAllEvents(isNull(), isNull(), isNull(), isNull(), eq(1), eq(9)))
                .thenReturn(PageResponse.<EventResponse>builder()
                        .items(List.of(response))
                        .total(1)
                        .page(1)
                        .pageSize(9)
                        .totalPages(1)
                        .build());

        mockMvc.perform(post("/api/v1/events")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.date").value("2027-02-14"))
                .andExpect(jsonPath("$.registeredUserIds").isArray());

        mockMvc.perform(get("/api/v1/events").param("category", "ALL").param("status", "ALL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.pageSize").value(9))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(id.toString()));

        mockMvc.perform(get("/api/v1/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("BMW Neue Klasse Pavilion"));

        mockMvc.perform(put("/api/v1/events/{id}", id)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));

        mockMvc.perform(delete("/api/v1/events/{id}", id).with(admin()))
                .andExpect(status().isNoContent());

        verify(eventService).deleteEvent(id);
    }

    @Test
    void shouldReturnStandardizedErrorsForValidationFiltersTypeMismatchNotFoundAndConflict() throws Exception {
        EventRequest invalid = EventRequest.builder().title("Hi").capacity(1).build();
        mockMvc.perform(post("/api/v1/events")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details.title").exists())
                .andExpect(jsonPath("$.details.capacity").exists());

        mockMvc.perform(get("/api/v1/events").param("category", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get("/api/v1/events").param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get("/api/v1/events/not-a-uuid").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(post("/api/v1/events")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        UUID missingId = UUID.randomUUID();
        when(eventService.getEventById(missingId))
                .thenThrow(new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found"));
        mockMvc.perform(get("/api/v1/events/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"));

        UUID lockedId = UUID.randomUUID();
        doThrow(new ConflictException("EVENT_HAS_REGISTRATIONS", "Registration history exists."))
                .when(eventService).deleteEvent(lockedId);
        mockMvc.perform(delete("/api/v1/events/{id}", lockedId).with(admin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EVENT_HAS_REGISTRATIONS"));
    }
}
