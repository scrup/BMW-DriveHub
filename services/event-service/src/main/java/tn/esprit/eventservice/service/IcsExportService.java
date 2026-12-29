package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.CalendarEventResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventHistory;
import tn.esprit.eventservice.enums.CalendarScope;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.exception.ConflictException;
import tn.esprit.eventservice.exception.ResourceNotFoundException;
import tn.esprit.eventservice.repository.EventHistoryRepository;
import tn.esprit.eventservice.repository.EventRepository;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Generates RFC 5545 iCalendar (.ics) exports in memory.
 * Uses UTC timestamps, RFC 5545 escaping, CRLF line endings, and UTF-8 safe 75-octet line folding.
 * Never includes personal data (userIds, ticket codes, emails).
 */
@Service
@RequiredArgsConstructor
public class IcsExportService {

    private static final String CRLF = "\r\n";
    private static final int MAX_LINE_OCTETS = 75;
    private static final DateTimeFormatter UTC_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private final EventRepository eventRepository;
    private final EventHistoryRepository eventHistoryRepository;
    private final ICalendarService calendarService;
    private final CalendarServiceImpl calendarServiceImpl;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    @Transactional(readOnly = true)
    public IcsDocument exportEvent(UUID eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("EVENT_NOT_FOUND", "Event not found: " + eventId));

        if (event.getStatus() == EventStatus.POSTPONED) {
            throw new ConflictException(
                    "EVENT_POSTPONED",
                    "Cannot export a postponed event without a confirmed date."
            );
        }

        ZoneId zoneId = resolveZoneId();
        CalendarServiceImpl.ParsedTimeRange range = calendarServiceImpl.parseTimeRange(event.getTimeRange());
        Instant startUtc = ZonedDateTime.of(event.getDate(), range.start(), zoneId).toInstant();
        Instant endUtc = ZonedDateTime.of(event.getDate(), range.end(), zoneId).toInstant();

        List<EventHistory> history = eventHistoryRepository.findByEventIdOrderByPerformedAtDescIdAsc(eventId);
        int sequence = history.size();
        Instant lastModified = history.isEmpty() ? safeInstant(event.getCreatedAt()) : safeInstant(history.get(0).getPerformedAt());
        String icsStatus = event.getStatus() == EventStatus.CANCELLED ? "CANCELLED" : "CONFIRMED";

        StringBuilder sb = new StringBuilder();
        appendCalendarHeader(sb, event.getTitle());
        appendVEvent(
                sb,
                event.getId(),
                event.getTitle(),
                event.getDescription(),
                event.getLocation() + ", " + event.getCity(),
                startUtc,
                endUtc,
                icsStatus,
                sequence,
                lastModified
        );
        appendCalendarFooter(sb);

        String filename = "bmw-drivehub-event-" + event.getId() + ".ics";
        return new IcsDocument(sb.toString().getBytes(StandardCharsets.UTF_8), filename);
    }

    @Transactional(readOnly = true)
    public IcsDocument exportEvents(LocalDate startDate, LocalDate endDate, CalendarScope scope, String userId) {
        CalendarScope effectiveScope = scope != null ? scope : CalendarScope.ALL;
        List<CalendarEventResponse> calendarEvents = calendarService.getCalendarEvents(
                startDate, endDate, null, null, null, effectiveScope, userId
        );

        // Exclude CANCELLED and POSTPONED by default in multi-event exports.
        List<CalendarEventResponse> exportable = calendarEvents.stream()
                .filter(e -> e.getStatus() != EventStatus.CANCELLED && e.getStatus() != EventStatus.POSTPONED)
                .toList();

        List<UUID> ids = exportable.stream().map(CalendarEventResponse::getId).toList();
        Map<UUID, Event> eventsById = new HashMap<>();
        Map<UUID, List<EventHistory>> historyByEventId = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Event ev : eventRepository.findAllById(ids)) {
                eventsById.put(ev.getId(), ev);
            }
            for (EventHistory h : eventHistoryRepository.findByEventIdInOrderByPerformedAtDescIdAsc(ids)) {
                historyByEventId.computeIfAbsent(h.getEvent().getId(), k -> new ArrayList<>()).add(h);
            }
        }

        StringBuilder sb = new StringBuilder();
        appendCalendarHeader(sb, "BMW DriveHub Events (" + effectiveScope.name() + ")");
        for (CalendarEventResponse item : exportable) {
            Event entity = eventsById.get(item.getId());
            if (entity == null || item.getStartDateTime() == null || item.getEndDateTime() == null) {
                continue;
            }
            List<EventHistory> history = historyByEventId.getOrDefault(item.getId(), List.of());
            int sequence = history.size();
            Instant lastModified = history.isEmpty()
                    ? safeInstant(entity.getCreatedAt())
                    : safeInstant(history.get(0).getPerformedAt());

            appendVEvent(
                    sb,
                    entity.getId(),
                    entity.getTitle(),
                    entity.getDescription(),
                    entity.getLocation() + ", " + entity.getCity(),
                    item.getStartDateTime().toInstant(),
                    item.getEndDateTime().toInstant(),
                    "CONFIRMED",
                    sequence,
                    lastModified
            );
        }
        appendCalendarFooter(sb);

        String filename = "bmw-drivehub-calendar-" + effectiveScope.name().toLowerCase() + "-" + startDate + "_" + endDate + ".ics";
        return new IcsDocument(sb.toString().getBytes(StandardCharsets.UTF_8), filename);
    }

    private void appendCalendarHeader(StringBuilder sb, String calendarName) {
        appendFoldedLine(sb, "BEGIN:VCALENDAR");
        appendFoldedLine(sb, "VERSION:2.0");
        appendFoldedLine(sb, "PRODID:-//BMW DriveHub//Event Service//EN");
        appendFoldedLine(sb, "CALSCALE:GREGORIAN");
        appendFoldedLine(sb, "METHOD:PUBLISH");
        appendFoldedLine(sb, "X-WR-CALNAME:" + escapeText(calendarName));
    }

    private void appendCalendarFooter(StringBuilder sb) {
        appendFoldedLine(sb, "END:VCALENDAR");
    }

    private void appendVEvent(
            StringBuilder sb,
            UUID eventId,
            String summary,
            String description,
            String location,
            Instant startUtc,
            Instant endUtc,
            String status,
            int sequence,
            Instant lastModified
    ) {
        appendFoldedLine(sb, "BEGIN:VEVENT");
        appendFoldedLine(sb, "UID:event-" + eventId + "@bmw-drivehub");
        appendFoldedLine(sb, "DTSTAMP:" + UTC_FORMAT.format(Instant.now()));
        appendFoldedLine(sb, "DTSTART:" + UTC_FORMAT.format(startUtc));
        appendFoldedLine(sb, "DTEND:" + UTC_FORMAT.format(endUtc));
        appendFoldedLine(sb, "SUMMARY:" + escapeText(summary));
        appendFoldedLine(sb, "DESCRIPTION:" + escapeText(description));
        appendFoldedLine(sb, "LOCATION:" + escapeText(location));
        appendFoldedLine(sb, "STATUS:" + status);
        appendFoldedLine(sb, "SEQUENCE:" + sequence);
        appendFoldedLine(sb, "LAST-MODIFIED:" + UTC_FORMAT.format(lastModified));
        appendFoldedLine(sb, "END:VEVENT");
    }

    /**
     * Escapes text according to RFC 5545 section 3.3.11.
     */
    String escapeText(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("\\", "\\\\")
                .replace("\r\n", "\\n")
                .replace("\r", "\\n")
                .replace("\n", "\\n")
                .replace(";", "\\;")
                .replace(",", "\\,");
    }

    /**
     * Folds a line at 75 UTF-8 octets max without splitting multi-byte UTF-8 characters (RFC 5545 section 3.1).
     */
    void appendFoldedLine(StringBuilder sb, String line) {
        byte[] allBytes = line.getBytes(StandardCharsets.UTF_8);
        if (allBytes.length <= MAX_LINE_OCTETS) {
            sb.append(line).append(CRLF);
            return;
        }

        int currentOctets = 0;
        boolean firstLine = true;
        int i = 0;
        while (i < line.length()) {
            int codePoint = line.codePointAt(i);
            String cpStr = new String(Character.toChars(codePoint));
            int cpBytes = cpStr.getBytes(StandardCharsets.UTF_8).length;
            int limit = firstLine ? MAX_LINE_OCTETS : MAX_LINE_OCTETS - 1; // continuation line starts with single space

            if (currentOctets + cpBytes > limit && currentOctets > 0) {
                sb.append(CRLF).append(' ');
                firstLine = false;
                currentOctets = 0;
            }
            sb.append(cpStr);
            currentOctets += cpBytes;
            i += Character.charCount(codePoint);
        }
        sb.append(CRLF);
    }

    private Instant safeInstant(Instant value) {
        return value != null ? value : Instant.now();
    }

    private ZoneId resolveZoneId() {
        return ZoneId.of(timezone != null && !timezone.isBlank() ? timezone.trim() : "Africa/Tunis");
    }

    public record IcsDocument(byte[] content, String filename) {
    }
}
