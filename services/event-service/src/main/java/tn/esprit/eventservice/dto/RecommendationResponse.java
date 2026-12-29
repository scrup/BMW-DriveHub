package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecommendationResponse {

    private EventResponse event;
    private double score;
    private boolean personalized;
    private List<RecommendationReason> reasons;
    private RecommendationScoreBreakdown scoreBreakdown;
}
