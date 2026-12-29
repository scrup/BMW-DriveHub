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
public class RecommendationScoreBreakdown {

    private double categoryAffinity;
    private double modelAffinity;
    private double historyAffinity;
    private double cityAffinity;
    private double popularityScore;
    private double availabilityAndTimingScore;
}
