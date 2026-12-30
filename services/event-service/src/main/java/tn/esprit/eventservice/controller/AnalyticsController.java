package tn.esprit.eventservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.eventservice.dto.AnalyticsOverviewResponse;
import tn.esprit.eventservice.dto.AnalyticsTimeseriesPoint;
import tn.esprit.eventservice.dto.CategoryAnalyticsResponse;
import tn.esprit.eventservice.dto.CityAnalyticsResponse;
import tn.esprit.eventservice.dto.ErrorResponse;
import tn.esprit.eventservice.dto.EventAnalyticsResponse;
import tn.esprit.eventservice.dto.EventRankingItem;
import tn.esprit.eventservice.dto.FeedbackAnalyticsResponse;
import tn.esprit.eventservice.dto.SessionAnalyticsResponse;
import tn.esprit.eventservice.dto.WaitingListAnalyticsResponse;
import tn.esprit.eventservice.enums.AnalyticsGranularity;
import tn.esprit.eventservice.enums.AnalyticsRankingMetric;
import tn.esprit.eventservice.enums.AnalyticsReportType;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.service.CsvExportService;
import tn.esprit.eventservice.service.IAnalyticsService;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@Tag(name = "Event Analytics & Export", description = "Administrative dashboard KPIs, timeseries, rankings, and CSV reporting (ADMIN)")
public class AnalyticsController {

    private final IAnalyticsService analyticsService;
    private final CsvExportService csvExportService;

    @Operation(summary = "Global dashboard overview (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Overview returned",
                    content = @Content(schema = @Schema(implementation = AnalyticsOverviewResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid filter range",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/overview")
    public ResponseEntity<AnalyticsOverviewResponse> getOverview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) String city
    ) {
        return ResponseEntity.ok(analyticsService.getOverview(startDate, endDate, category, status, city));
    }

    @Operation(summary = "Detailed analytics for a single event (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Event analytics returned",
                    content = @Content(schema = @Schema(implementation = EventAnalyticsResponse.class))),
            @ApiResponse(responseCode = "404", description = "Event not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/events/{eventId}")
    public ResponseEntity<EventAnalyticsResponse> getEventAnalytics(@PathVariable UUID eventId) {
        return ResponseEntity.ok(analyticsService.getEventAnalytics(eventId));
    }

    @Operation(summary = "Event metrics timeseries by day/week/month/year (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Timeseries returned"),
            @ApiResponse(responseCode = "400", description = "Invalid filter range",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/timeseries")
    public ResponseEntity<List<AnalyticsTimeseriesPoint>> getTimeseries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "MONTH") AnalyticsGranularity granularity
    ) {
        return ResponseEntity.ok(
                analyticsService.getTimeseries(startDate, endDate, category, status, city, granularity)
        );
    }

    @Operation(summary = "Analytics grouped by event category (ADMIN)")
    @GetMapping("/categories")
    public ResponseEntity<List<CategoryAnalyticsResponse>> getCategoryAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) String city
    ) {
        return ResponseEntity.ok(analyticsService.getCategoryAnalytics(startDate, endDate, status, city));
    }

    @Operation(summary = "Analytics grouped by city (ADMIN)")
    @GetMapping("/cities")
    public ResponseEntity<List<CityAnalyticsResponse>> getCityAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) EventStatus status
    ) {
        return ResponseEntity.ok(analyticsService.getCityAnalytics(startDate, endDate, category, status));
    }

    @Operation(summary = "Waiting list conversion & expiration analytics (ADMIN)")
    @GetMapping("/waiting-list")
    public ResponseEntity<WaitingListAnalyticsResponse> getWaitingListAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) String city
    ) {
        return ResponseEntity.ok(
                analyticsService.getWaitingListAnalytics(startDate, endDate, category, status, city)
        );
    }

    @Operation(summary = "Session popularity and fill-rate analytics (ADMIN)")
    @GetMapping("/sessions")
    public ResponseEntity<SessionAnalyticsResponse> getSessionAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return ResponseEntity.ok(
                analyticsService.getSessionAnalytics(startDate, endDate, category, status, city, limit)
        );
    }

    @Operation(summary = "Published feedback, ratings, and sentiment analytics (ADMIN)")
    @GetMapping("/feedback")
    public ResponseEntity<FeedbackAnalyticsResponse> getFeedbackAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) String city
    ) {
        return ResponseEntity.ok(
                analyticsService.getFeedbackAnalytics(startDate, endDate, category, status, city)
        );
    }

    @Operation(summary = "Event rankings by popularity, fill rate, attendance, or satisfaction (ADMIN)")
    @GetMapping("/rankings")
    public ResponseEntity<List<EventRankingItem>> getRankings(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "POPULARITY") AnalyticsRankingMetric metric,
            @RequestParam(defaultValue = "10") int limit
    ) {
        return ResponseEntity.ok(
                analyticsService.getRankings(startDate, endDate, category, status, city, metric, limit)
        );
    }

    @Operation(
            summary = "Export analytics report as Excel-compatible CSV (ADMIN)",
            description = "Generates an in-memory UTF-8 BOM CSV with formula-injection protection and no sensitive personal data."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "CSV file generated"),
            @ApiResponse(responseCode = "400", description = "Invalid report type or filter range",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping(value = "/export.csv", produces = "text/csv")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(defaultValue = "EVENTS") AnalyticsReportType reportType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) EventStatus status,
            @RequestParam(required = false) String city
    ) {
        byte[] bytes = csvExportService.exportCsv(reportType, startDate, endDate, category, status, city);
        String filename = "bmw-events-" + reportType.name().toLowerCase(Locale.ROOT) + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(bytes);
    }
}
