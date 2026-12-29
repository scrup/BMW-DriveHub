package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.RecommendationResponse;
import tn.esprit.eventservice.dto.UserPreferenceResponse;
import tn.esprit.eventservice.enums.EventCategory;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface IRecommendationService {

    List<RecommendationResponse> getPersonalizedRecommendations(
            String userId,
            int limit,
            EventCategory category,
            String city,
            LocalDate startDate,
            LocalDate endDate
    );

    List<RecommendationResponse> getSimilarEvents(UUID eventId, int limit);

    UserPreferenceResponse getUserPreferences(String userId);

    List<RecommendationResponse> getTrendingEvents(int limit);
}
