package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.EventRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.LocalDate;
import java.util.UUID;

public interface IEventService {

    EventResponse createEvent(EventRequest request);

    EventResponse updateEvent(UUID id, EventRequest request);

    void deleteEvent(UUID id);

    EventResponse getEventById(UUID id);

    EventResponse getEventById(UUID id, String currentUserId);

    PageResponse<EventResponse> getAllEvents(
            String search,
            EventCategory category,
            EventStatus status,
            LocalDate date,
            int page,
            int pageSize
    );

    PageResponse<EventResponse> getAllEvents(
            String search,
            EventCategory category,
            EventStatus status,
            LocalDate date,
            int page,
            int pageSize,
            String currentUserId
    );
}
