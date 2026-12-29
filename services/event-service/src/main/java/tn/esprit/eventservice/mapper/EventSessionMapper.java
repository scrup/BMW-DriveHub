package tn.esprit.eventservice.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.eventservice.dto.EventSessionRequest;
import tn.esprit.eventservice.dto.EventSessionResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.enums.SessionStatus;

@Component
public class EventSessionMapper {

    public EventSession toEntity(EventSessionRequest request, Event event) {
        return EventSession.builder()
                .event(event)
                .title(request.getTitle())
                .description(request.getDescription())
                .type(request.getType())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .location(request.getLocation())
                .speaker(request.getSpeaker())
                .capacity(request.getCapacity())
                .bookingRequired(request.getBookingRequired() != null ? request.getBookingRequired() : Boolean.TRUE)
                .status(SessionStatus.SCHEDULED)
                .build();
    }

    public void updateEntity(EventSession session, EventSessionRequest request) {
        session.setTitle(request.getTitle());
        session.setDescription(request.getDescription());
        session.setType(request.getType());
        session.setStartTime(request.getStartTime());
        session.setEndTime(request.getEndTime());
        session.setLocation(request.getLocation());
        session.setSpeaker(request.getSpeaker());
        session.setCapacity(request.getCapacity());
        session.setBookingRequired(request.getBookingRequired() != null ? request.getBookingRequired() : Boolean.TRUE);
    }

    public EventSessionResponse toResponse(
            EventSession session,
            SessionStatus effectiveStatus,
            long bookedCount,
            boolean bookedByCurrentUser
    ) {
        long availableSpots = Math.max(0L, session.getCapacity() - bookedCount);
        return EventSessionResponse.builder()
                .id(session.getId())
                .eventId(session.getEvent().getId())
                .title(session.getTitle())
                .description(session.getDescription())
                .type(session.getType())
                .startTime(session.getStartTime())
                .endTime(session.getEndTime())
                .location(session.getLocation())
                .speaker(session.getSpeaker())
                .capacity(session.getCapacity())
                .bookingRequired(session.getBookingRequired())
                .status(effectiveStatus)
                .bookedCount(bookedCount)
                .availableSpots(availableSpots)
                .bookedByCurrentUser(bookedByCurrentUser)
                .createdAt(session.getCreatedAt())
                .updatedAt(session.getUpdatedAt())
                .build();
    }
}
