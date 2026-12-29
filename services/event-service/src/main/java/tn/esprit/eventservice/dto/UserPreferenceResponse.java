package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.EventCategory;

import java.util.List;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPreferenceResponse {

    private boolean personalized;
    private long favoriteCount;
    private long confirmedRegistrationCount;
    private long attendedEventCount;
    private long publishedFeedbackCount;
    private Map<EventCategory, Double> categoryAffinities;
    private List<String> preferredModels;
    private List<String> preferredCities;
    private List<EventCategory> dislikedCategories;
}
