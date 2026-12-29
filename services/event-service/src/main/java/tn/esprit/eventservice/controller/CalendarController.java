package tn.esprit.eventservice.controller;

import tn.esprit.eventservice.config.CurrentSubject;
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
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.CalendarConflictRequest;
import tn.esprit.eventservice.dto.CalendarConflictResponse;
import tn.esprit.eventservice.dto.CalendarEventResponse;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.enums.CalendarScope;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.service.ICalendarService;
import tn.esprit.eventservice.service.IcsExportService;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Tag(
        name = "Calendar & ICS Export",
        description = "Interactive calendar feed (FullCalendar-ready), RFC 5545 .ics export, and venue/schedule conflict detection"
)
public class CalendarController {

    private static final MediaType TEXT_CALENDAR_UTF8 = MediaType.parseMediaType("text/calendar;charset=UTF-8");
    private static final String CONFLICT_EXAMPLE = """
            {
              "date": "2027-02-14",
              "timeRange": "17:00 – 20:00",
              "city": "Munich",
              "location": "BMW Welt Main Atrium"
            }
            """;

    private final ICalendarService calendarService;
    private final IcsExportService icsExportService;

    @GetMapping("/api/v1/events/calendar")
    @Operation(
            summary = "Get calendar events in an inclusive date range (max 366 days)",
            description = "Returns ISO-8601 OffsetDateTime values in event.timezone (default Africa/Tunis), effective status, availability, and caller flags. "
                    + "Personal scopes use the authenticated participant."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Calendar events retrieved"),
            @ApiResponse(responseCode = "400", description = "Invalid date range, scope or filter", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<List<CalendarEventResponse>> getCalendarEvents(
            @Parameter(description = "Inclusive start date (YYYY-MM-DD)", required = true, example = "2027-01-01")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @Parameter(description = "Inclusive end date (YYYY-MM-DD, max 366 days span)", required = true, example = "2027-03-31")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @Parameter(description = "EventCategory value or 'ALL'")
            @RequestParam(required = false) String category,
            @Parameter(description = "EventStatus value or 'ALL'")
            @RequestParam(required = false) String status,
            @Parameter(description = "Case-insensitive search on title, city, or location")
            @RequestParam(required = false) String search,
            @Parameter(description = "Scope: ALL, REGISTERED, or FAVORITES (default: ALL)")
            @RequestParam(required = false, defaultValue = "ALL") String scope,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        return ResponseEntity.ok(calendarService.getCalendarEvents(
                startDate,
                endDate,
                parseCategoryFilter(category),
                parseStatusFilter(status),
                search,
                parseScope(scope),
                userId
        ));
    }

    @GetMapping(value = "/api/v1/events/{eventId}/calendar.ics", produces = "text/calendar;charset=UTF-8")
    @Operation(
            summary = "Export a single event as an iCalendar (.ics) file",
            description = "RFC 5545 export with UTC timestamps, stable UID, SEQUENCE/LAST-MODIFIED from history, and no personal data. "
                    + "CANCELLED events export with STATUS:CANCELLED; POSTPONED events without a confirmed date are rejected."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "ICS calendar file", content = @Content(mediaType = "text/calendar")),
            @ApiResponse(responseCode = "400", description = "Invalid UUID", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Event is POSTPONED without confirmed date", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<byte[]> exportSingleEventIcs(
            @Parameter(description = "Event UUID", required = true)
            @PathVariable UUID eventId
    ) {
        IcsExportService.IcsDocument doc = icsExportService.exportEvent(eventId);
        return buildIcsResponse(doc);
    }

    @GetMapping(value = "/api/v1/calendar/export.ics", produces = "text/calendar;charset=UTF-8")
    @Operation(
            summary = "Export multiple events as an iCalendar (.ics) file",
            description = "Excludes CANCELLED and POSTPONED events by default. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "ICS calendar file", content = @Content(mediaType = "text/calendar")),
            @ApiResponse(responseCode = "400", description = "Invalid date range or scope", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<byte[]> exportCalendarIcs(
            @Parameter(description = "Inclusive start date (YYYY-MM-DD)", required = true, example = "2027-01-01")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @Parameter(description = "Inclusive end date (YYYY-MM-DD, max 366 days span)", required = true, example = "2027-03-31")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @Parameter(description = "Scope: ALL, REGISTERED, or FAVORITES (default: ALL)")
            @RequestParam(required = false, defaultValue = "ALL") String scope,
            @Parameter(hidden = true) @CurrentSubject String userId
    ) {
        IcsExportService.IcsDocument doc = icsExportService.exportEvents(
                startDate, endDate, parseScope(scope), userId
        );
        return buildIcsResponse(doc);
    }

    @PostMapping("/api/v1/events/calendar/conflicts")
    @Operation(
            summary = "Detect overlapping active events at the same venue (informative only)",
            description = "Ignores CANCELLED, POSTPONED, and optional excludeEventId. Consecutive non-overlapping hours are not conflicts. "

    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Conflict report", content = @Content(schema = @Schema(implementation = CalendarConflictResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid payload or time range", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<CalendarConflictResponse> detectConflicts(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = CalendarConflictRequest.class),
                            examples = @ExampleObject(name = "ConflictCheck", value = CONFLICT_EXAMPLE)
                    )
            )
            @Valid @RequestBody CalendarConflictRequest request
    ) {
        return ResponseEntity.ok(calendarService.detectConflicts(request));
    }

    private ResponseEntity<byte[]> buildIcsResponse(IcsExportService.IcsDocument doc) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(doc.filename())
                .build();
        return ResponseEntity.ok()
                .contentType(TEXT_CALENDAR_UTF8)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(doc.content());
    }

    private CalendarScope parseScope(String rawScope) {
        if (rawScope == null || rawScope.isBlank()) {
            return CalendarScope.ALL;
        }
        try {
            return CalendarScope.valueOf(rawScope.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    "INVALID_PARAMETER",
                    "Invalid value for parameter 'scope'. Allowed values: ALL, REGISTERED, FAVORITES."
            );
        }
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
