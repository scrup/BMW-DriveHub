package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WaitingListAnalyticsResponse {

    private long totalEntries;
    private long waitingCount;
    private long offeredCount;
    private long confirmedCount;
    private long expiredCount;
    private long cancelledCount;
    private double conversionRate;
    private double expirationRate;
    private Double averageWaitMinutes;
}
