package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.dto.AnalyticsOverviewResponse;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.enums.AnalyticsReportType;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.SentimentType;
import tn.esprit.eventservice.exception.BusinessException;
import tn.esprit.eventservice.service.AnalyticsServiceImpl.AnalyticsDataset;
import tn.esprit.eventservice.service.AnalyticsServiceImpl.EventRow;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/**
 * In-memory Excel-compatible CSV export service with UTF-8 BOM and formula-injection protection.
 */
@Service
@RequiredArgsConstructor
public class CsvExportService {

    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final String CRLF = "\r\n";

    private final AnalyticsServiceImpl analyticsService;

    @Transactional(readOnly = true)
    public byte[] exportCsv(
            AnalyticsReportType reportType,
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city
    ) {
        if (reportType == null) {
            throw new BusinessException("INVALID_REPORT_TYPE", "reportType is required.");
        }

        StringBuilder sb = new StringBuilder();
        switch (reportType) {
            case EVENTS -> writeEventsReport(sb, analyticsService.loadDataset(startDate, endDate, category, status, city));
            case REGISTRATIONS -> writeRegistrationsReport(sb, analyticsService.loadDataset(startDate, endDate, category, status, city));
            case ATTENDANCE -> writeAttendanceReport(sb, analyticsService.loadDataset(startDate, endDate, category, status, city));
            case WAITING_LIST -> writeWaitingListReport(sb, analyticsService.loadDataset(startDate, endDate, category, status, city));
            case SESSIONS -> writeSessionsReport(sb, analyticsService.loadDataset(startDate, endDate, category, status, city));
            case FEEDBACK -> writeFeedbackReport(sb, analyticsService.loadDataset(startDate, endDate, category, status, city));
            case SUMMARY -> writeSummaryReport(sb, analyticsService.getOverview(startDate, endDate, category, status, city));
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(UTF8_BOM);
        out.writeBytes(sb.toString().getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private void writeEventsReport(StringBuilder sb, AnalyticsDataset dataset) {
        appendRow(sb, "eventId", "title", "category", "city", "date", "timeRange", "effectiveStatus", "capacity", "confirmedRegistrations", "fillRatePercent", "favoritesCount");
        for (EventRow r : dataset.rows()) {
            double fillRate = r.event().getCapacity() > 0
                    ? Math.round((r.confirmedRegistrations() * 10000.0) / r.event().getCapacity()) / 100.0
                    : 0.0;
            appendRow(sb,
                    r.event().getId(),
                    r.event().getTitle(),
                    r.event().getCategory(),
                    r.event().getCity(),
                    r.event().getDate(),
                    r.event().getTimeRange(),
                    r.effectiveStatus(),
                    r.event().getCapacity(),
                    r.confirmedRegistrations(),
                    fillRate,
                    r.favoritesCount()
            );
        }
    }

    private void writeRegistrationsReport(StringBuilder sb, AnalyticsDataset dataset) {
        appendRow(sb, "eventId", "title", "date", "effectiveStatus", "capacity", "confirmedRegistrations", "cancelledRegistrations");
        for (EventRow r : dataset.rows()) {
            appendRow(sb,
                    r.event().getId(),
                    r.event().getTitle(),
                    r.event().getDate(),
                    r.effectiveStatus(),
                    r.event().getCapacity(),
                    r.confirmedRegistrations(),
                    r.cancelledRegistrations()
            );
        }
    }

    private void writeAttendanceReport(StringBuilder sb, AnalyticsDataset dataset) {
        appendRow(sb, "eventId", "title", "date", "confirmedRegistrations", "checkedInCount", "noShowCount", "attendanceRatePercent", "noShowRatePercent");
        for (EventRow r : dataset.rows()) {
            if (r.effectiveStatus() != EventStatus.COMPLETED) {
                continue;
            }
            long noShow = Math.max(0L, r.confirmedRegistrations() - r.checkedInCount());
            double attRate = r.confirmedRegistrations() > 0
                    ? Math.round((r.checkedInCount() * 10000.0) / r.confirmedRegistrations()) / 100.0
                    : 0.0;
            double noShowRate = r.confirmedRegistrations() > 0
                    ? Math.round((noShow * 10000.0) / r.confirmedRegistrations()) / 100.0
                    : 0.0;
            appendRow(sb,
                    r.event().getId(),
                    r.event().getTitle(),
                    r.event().getDate(),
                    r.confirmedRegistrations(),
                    r.checkedInCount(),
                    noShow,
                    attRate,
                    noShowRate
            );
        }
    }

    private void writeWaitingListReport(StringBuilder sb, AnalyticsDataset dataset) {
        appendRow(sb, "eventId", "title", "date", "waitingCount", "offeredCount", "confirmedCount", "expiredCount", "cancelledCount");
        for (EventRow r : dataset.rows()) {
            appendRow(sb,
                    r.event().getId(),
                    r.event().getTitle(),
                    r.event().getDate(),
                    r.waitingCount(),
                    r.offeredCount(),
                    r.convertedWaitingCount(),
                    r.expiredWaitingCount(),
                    r.cancelledWaitingCount()
            );
        }
    }

    private void writeSessionsReport(StringBuilder sb, AnalyticsDataset dataset) {
        appendRow(sb, "sessionId", "eventId", "eventTitle", "sessionTitle", "type", "startTime", "endTime", "location", "capacity", "confirmedBookings", "status");
        for (EventSession s : dataset.sessions()) {
            long booked = dataset.sessionBookedCounts().getOrDefault(s.getId(), 0L);
            appendRow(sb,
                    s.getId(),
                    s.getEvent().getId(),
                    s.getEvent().getTitle(),
                    s.getTitle(),
                    s.getType(),
                    s.getStartTime(),
                    s.getEndTime(),
                    s.getLocation(),
                    s.getCapacity(),
                    booked,
                    s.getStatus()
            );
        }
    }

    private void writeFeedbackReport(StringBuilder sb, AnalyticsDataset dataset) {
        appendRow(sb, "eventId", "title", "publishedCount", "averageOverallRating", "positiveCount", "neutralCount", "negativeCount", "unknownCount");
        for (EventRow r : dataset.rows()) {
            double avg = r.publishedFeedbackCount() > 0
                    ? Math.round((r.overallRatingSum() / r.publishedFeedbackCount()) * 100.0) / 100.0
                    : 0.0;
            appendRow(sb,
                    r.event().getId(),
                    r.event().getTitle(),
                    r.publishedFeedbackCount(),
                    avg,
                    r.sentimentCounts().getOrDefault(SentimentType.POSITIVE, 0L),
                    r.sentimentCounts().getOrDefault(SentimentType.NEUTRAL, 0L),
                    r.sentimentCounts().getOrDefault(SentimentType.NEGATIVE, 0L),
                    r.sentimentCounts().getOrDefault(SentimentType.UNKNOWN, 0L)
            );
        }
    }

    private void writeSummaryReport(StringBuilder sb, AnalyticsOverviewResponse overview) {
        appendRow(sb, "metric", "value");
        appendRow(sb, "totalEvents", overview.getTotalEvents());
        appendRow(sb, "operationalCapacity", overview.getOperationalCapacity());
        appendRow(sb, "totalConfirmedRegistrations", overview.getTotalConfirmedRegistrations());
        appendRow(sb, "overallFillRatePercent", overview.getOverallFillRate());
        appendRow(sb, "completedEventsCount", overview.getCompletedEventsCount());
        appendRow(sb, "checkedInCount", overview.getCheckedInCount());
        appendRow(sb, "noShowCount", overview.getNoShowCount());
        appendRow(sb, "attendanceRatePercent", overview.getAttendanceRate());
        appendRow(sb, "noShowRatePercent", overview.getNoShowRate());
        appendRow(sb, "totalFavorites", overview.getTotalFavorites());
        appendRow(sb, "totalSessions", overview.getTotalSessions());
        appendRow(sb, "totalSessionBookings", overview.getTotalSessionBookings());
        appendRow(sb, "publishedFeedbackCount", overview.getPublishedFeedbackCount());
        appendRow(sb, "averageOverallRating", overview.getAverageOverallRating());
    }

    private void appendRow(StringBuilder sb, Object... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsvCell(cells[i]));
        }
        sb.append(CRLF);
    }

    static String escapeCsvCell(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        // Guard against Excel / LibreOffice CSV formula injection.
        if (!text.isEmpty()) {
            char first = text.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                text = "'" + text;
            }
        }
        boolean needsQuotes = text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r");
        if (!needsQuotes) {
            return text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
