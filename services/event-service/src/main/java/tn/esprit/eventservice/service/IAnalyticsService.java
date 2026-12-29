package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.AnalyticsOverviewResponse;
import tn.esprit.eventservice.dto.AnalyticsTimeseriesPoint;
import tn.esprit.eventservice.dto.CategoryAnalyticsResponse;
import tn.esprit.eventservice.dto.CityAnalyticsResponse;
import tn.esprit.eventservice.dto.EventAnalyticsResponse;
import tn.esprit.eventservice.dto.EventRankingItem;
import tn.esprit.eventservice.dto.FeedbackAnalyticsResponse;
import tn.esprit.eventservice.dto.SessionAnalyticsResponse;
import tn.esprit.eventservice.dto.WaitingListAnalyticsResponse;
import tn.esprit.eventservice.enums.AnalyticsGranularity;
import tn.esprit.eventservice.enums.AnalyticsRankingMetric;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface IAnalyticsService {

    AnalyticsOverviewResponse getOverview(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city
    );

    EventAnalyticsResponse getEventAnalytics(UUID eventId);

    List<AnalyticsTimeseriesPoint> getTimeseries(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city,
            AnalyticsGranularity granularity
    );

    List<CategoryAnalyticsResponse> getCategoryAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventStatus status,
            String city
    );

    List<CityAnalyticsResponse> getCityAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status
    );

    WaitingListAnalyticsResponse getWaitingListAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city
    );

    SessionAnalyticsResponse getSessionAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city,
            int limit
    );

    FeedbackAnalyticsResponse getFeedbackAnalytics(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city
    );

    List<EventRankingItem> getRankings(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String city,
            AnalyticsRankingMetric metric,
            int limit
    );
}
