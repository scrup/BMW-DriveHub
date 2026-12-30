package tn.esprit.eventservice.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.FavoriteResponse;
import tn.esprit.eventservice.entity.Favorite;

import java.util.Objects;

@Component
public class FavoriteMapper {

    public FavoriteResponse toResponse(Favorite favorite, EventResponse eventResponse) {
        Objects.requireNonNull(favorite, "Favorite must not be null");
        Objects.requireNonNull(eventResponse, "EventResponse must not be null");

        return FavoriteResponse.builder()
                .id(favorite.getId())
                .event(eventResponse)
                .createdAt(favorite.getCreatedAt())
                .build();
    }
}
