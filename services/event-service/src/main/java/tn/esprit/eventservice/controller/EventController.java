package tn.esprit.eventservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.service.IEventService;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/events")
@RequiredArgsConstructor
@Tag(name = "Events", description = "BMW DriveHub event management endpoints (CRUD, search, filters, pagination)")
public class EventController {

    private static final String EVENT_REQUEST_EXAMPLE = """
            {
              "title": "BMW Neue Klasse Winter Pavilion",
              "category": "EXHIBITION",
              "status": "REGISTRATION_OPEN",
              "date": "2027-02-14",
              "timeRange": "17:00 – 21:30",
              "location": "BMW Welt Main Atrium",
              "city": "Munich",
              "capacity": 120,
              "featuredModels": ["BMW i7 xDrive60", "BMW i5 M60 xDrive"],
              "imageUrl": "/src/assets/images/bmw_neue_klasse_pavilion_1796241367004.jpg",
              "description": "Private architectural evening showcasing BMW electric flagship craftsmanship."
            }
            """;

    private static final String EVENT_UPDATE_EXAMPLE = """
            {
              "title": "BMW M Alpine Performance Track Day",
              "category": "TRACK_EXPERIENCE",
              "status": "REGISTRATION_OPEN",
              "date": "2027-03-20",
              "timeRange": "09:00 – 16:30",
              "location": "Salzburgring Motorsport Circuit",
              "city": "Salzburg / Munich",
              "capacity": 40,
              "featuredModels": ["BMW M3 Competition", "BMW M4 Competition"],
              "imageUrl": "/src/assets/images/bmw_track_experience_1796240057205.jpg",
              "description": "Guided circuit sessions led by BMW M driving instructors."
            }
            """;

    private final IEventService eventService;

    @PostMapping
    @Operation(
            summary = "Create a new BMW event",
            description = "Validates fields, single-day hours (HH:mm – HH:mm or HH:mm - HH:mm), future date/time in configured timezone, and initial status (UPCOMING or REGISTRATION_OPEN)."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "Event created successfully",
                    content = @Content(schema = @Schema(implementation = EventResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid payload, past date/time, invalid time range, or disallowed initial status",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<EventResponse> createEvent(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = "Event creation payload",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = EventRequest.class),
                            examples = @ExampleObject(name = "ExhibitionEvent", value = EVENT_REQUEST_EXAMPLE)
                    )
            )
            @Valid @RequestBody EventRequest request
    ) {
        EventResponse created = eventService.createEvent(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @Operation(
            summary = "List events with search, filters, and 1-based pagination",
            description = "Returns events sorted deterministically by date ASC then id ASC. Both category and status accept 'ALL' as no filter. Default pagination matches the frontend (page=1, pageSize=9)."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Paginated list of events"
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid pagination or filter parameter",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<PageResponse<EventResponse>> getAllEvents(
            @Parameter(description = "Case-insensitive search on title, city, or location")
            @RequestParam(required = false) String search,
            @Parameter(description = "EventCategory value or 'ALL'")
            @RequestParam(required = false) String category,
            @Parameter(description = "EventStatus value or 'ALL'")
            @RequestParam(required = false) String status,
            @Parameter(description = "Filter by event date (YYYY-MM-DD)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "1-based page number (default: 1)")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "Page size between 1 and 100 (default: 9)")
            @RequestParam(defaultValue = "9") int pageSize
    ) {
        EventCategory parsedCategory = parseCategoryFilter(category);
        EventStatus parsedStatus = parseStatusFilter(status);
        PageResponse<EventResponse> response = eventService.getAllEvents(
                search, parsedCategory, parsedStatus, date, page, pageSize
        );
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get an event by ID",
            description = "Returns the event with computed registeredCount and effective status. Public calls return an empty registeredUserIds list."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Event found",
                    content = @Content(schema = @Schema(implementation = EventResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid UUID format",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<EventResponse> getEventById(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(eventService.getEventById(id));
    }

    @PutMapping("/{id}")
    @Operation(
            summary = "Update an existing event",
            description = "Updates editable event fields while preserving id, createdAt, and registrations. Uses pessimistic write locking and enforces status/capacity invariants."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Event updated successfully",
                    content = @Content(schema = @Schema(implementation = EventResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid payload or incoherent status/date transition",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "Event is completed or capacity is below confirmed registrations",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<EventResponse> updateEvent(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = "Event update payload",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = EventRequest.class),
                            examples = @ExampleObject(name = "TrackExperienceEvent", value = EVENT_UPDATE_EXAMPLE)
                    )
            )
            @Valid @RequestBody EventRequest request
    ) {
        return ResponseEntity.ok(eventService.updateEvent(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Delete an event",
            description = "Deletes an event only if it has no registration history (including cancelled registrations)."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Event deleted successfully"),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid UUID format",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "Event cannot be deleted because registration history exists",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))
            )
    })
    public ResponseEntity<Void> deleteEvent(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID id
    ) {
        eventService.deleteEvent(id);
        return ResponseEntity.noContent().build();
    }

    private EventCategory parseCategoryFilter(String rawCategory) {
        if (rawCategory == null || rawCategory.isBlank() || "ALL".equalsIgnoreCase(rawCategory.trim())) {
            return null;
        }
        try {
            return EventCategory.valueOf(rawCategory.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    "INVALID_PARAMETER",
                    "Invalid value for parameter 'category'. Allowed values: ALL, EXHIBITION, OPEN_DAY, AUTOMOTIVE_MEETUP, TRACK_EXPERIENCE."
            );
        }
    }

    private EventStatus parseStatusFilter(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank() || "ALL".equalsIgnoreCase(rawStatus.trim())) {
            return null;
        }
        try {
            return EventStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    "INVALID_PARAMETER",
                    "Invalid value for parameter 'status'. Allowed values: ALL, UPCOMING, REGISTRATION_OPEN, FULL, COMPLETED, CANCELLED, POSTPONED."
            );
        }
    }
}
