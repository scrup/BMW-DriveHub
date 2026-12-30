package tn.esprit.eventservice.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.eventservice.dto.EventCoordinates;
import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.entity.Event;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Component
public class EventMapper {

    public Event toEntity(EventRequest request) {
        Objects.requireNonNull(request, "EventRequest must not be null");

        Event event = Event.builder()
                .title(trimIfNotNull(request.getTitle()))
                .category(request.getCategory())
                .status(request.getStatus())
                .date(request.getDate())
                .timeRange(trimIfNotNull(request.getTimeRange()))
                .location(trimIfNotNull(request.getLocation()))
                .city(trimIfNotNull(request.getCity()))
                .capacity(request.getCapacity())
                .featuredModels(copyModels(request.getFeaturedModels()))
                .imageUrl(trimIfNotNull(request.getImageUrl()))
                .description(trimIfNotNull(request.getDescription()))
                .build();
        setCoordinates(event, request.getCoordinates());
        return event;
    }

    /**
     * Updates editable fields on an existing managed/detached {@link Event}.
     * Explicitly preserves {@code id}, {@code createdAt}, and {@code registrations}.
     */
    public void updateEntity(Event event, EventRequest request) {
        Objects.requireNonNull(event, "Event must not be null");
        Objects.requireNonNull(request, "EventRequest must not be null");

        event.setTitle(trimIfNotNull(request.getTitle()));
        event.setCategory(request.getCategory());
        event.setStatus(request.getStatus());
        event.setDate(request.getDate());
        event.setTimeRange(trimIfNotNull(request.getTimeRange()));
        String location = trimIfNotNull(request.getLocation());
        String city = trimIfNotNull(request.getCity());
        if (request.isCoordinatesSpecified() || request.getCoordinates() != null
                || !Objects.equals(event.getLocation(), location) || !Objects.equals(event.getCity(), city)) {
            setCoordinates(event, request.getCoordinates());
        }
        event.setLocation(location);
        event.setCity(city);
        event.setCapacity(request.getCapacity());

        List<String> updatedModels = copyModels(request.getFeaturedModels());
        if (event.getFeaturedModels() == null) {
            event.setFeaturedModels(updatedModels);
        } else {
            event.getFeaturedModels().clear();
            event.getFeaturedModels().addAll(updatedModels);
        }

        event.setImageUrl(trimIfNotNull(request.getImageUrl()));
        event.setDescription(trimIfNotNull(request.getDescription()));
    }

    /**
     * Maps an {@link Event} to {@link EventResponse} using derived registration data
     * computed by the service layer.
     */
    public EventResponse toResponse(Event event, long registeredCount, List<String> registeredUserIds) {
        Objects.requireNonNull(event, "Event must not be null");

        return EventResponse.builder()
                .id(event.getId())
                .title(event.getTitle())
                .category(event.getCategory())
                .status(event.getStatus())
                .date(event.getDate())
                .timeRange(event.getTimeRange())
                .location(event.getLocation())
                .city(event.getCity())
                .coordinates(event.getLatitude() != null && event.getLongitude() != null
                        ? new EventCoordinates(event.getLatitude(), event.getLongitude()) : null)
                .capacity(event.getCapacity())
                .registeredCount(registeredCount)
                .registeredUserIds(copyStrings(registeredUserIds))
                .featuredModels(copyStrings(event.getFeaturedModels()))
                .imageUrl(event.getImageUrl())
                .description(event.getDescription())
                .createdAt(event.getCreatedAt())
                .cancellationReason(event.getCancellationReason())
                .cancelledAt(event.getCancelledAt())
                .postponementReason(event.getPostponementReason())
                .postponedAt(event.getPostponedAt())
                .build();
    }

    private List<String> copyModels(List<String> source) {
        if (source == null) {
            return new ArrayList<>();
        }
        List<String> copy = new ArrayList<>();
        for (String value : source) {
            if (value != null) {
                copy.add(value.trim());
            }
        }
        return copy;
    }

    private void setCoordinates(Event event, EventCoordinates coordinates) {
        event.setLatitude(coordinates == null ? null : coordinates.latitude());
        event.setLongitude(coordinates == null ? null : coordinates.longitude());
    }

    private List<String> copyStrings(List<String> source) {
        return source == null ? new ArrayList<>() : new ArrayList<>(source);
    }

    private String trimIfNotNull(String value) {
        return value == null ? null : value.trim();
    }
}
