package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.SessionType;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SessionAnalyticsResponse {

    private long totalSessions;
    private long scheduledSessions;
    private long cancelledSessions;
    private long completedSessions;
    private long totalSessionCapacity;
    private long confirmedBookings;
    private double overallFillRate;
    private List<SessionPopularityItem> topSessions;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SessionPopularityItem {
        private UUID sessionId;
        private UUID eventId;
        private String eventTitle;
        private String sessionTitle;
        private SessionType type;
        private int capacity;
        private long confirmedBookings;
        private double fillRate;
    }
}
