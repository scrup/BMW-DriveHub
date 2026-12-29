package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.FavoriteCountResponse;
import tn.esprit.eventservice.dto.FavoriteResponse;
import tn.esprit.eventservice.dto.FavoriteStatusResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.util.List;
import java.util.UUID;

public interface IFavoriteService {

    AddFavoriteResult addFavorite(UUID eventId, String userId);

    void removeFavorite(UUID eventId, String userId);

    PageResponse<FavoriteResponse> getMyFavorites(
            String userId,
            String search,
            EventCategory category,
            EventStatus status,
            String sortBy,
            int page,
            int pageSize
    );

    FavoriteStatusResponse getFavoriteStatus(UUID eventId, String userId);

    FavoriteCountResponse getFavoriteCount(UUID eventId);

    List<UUID> getMyFavoriteEventIds(String userId);

    record AddFavoriteResult(FavoriteResponse response, boolean created) {
    }
}
