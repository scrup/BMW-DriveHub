package tn.esprit.eventservice.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.eventservice.dto.SessionBookingResponse;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.EventSession;
import tn.esprit.eventservice.entity.Registration;
import tn.esprit.eventservice.entity.SessionBooking;

@Component
public class SessionBookingMapper {

    public SessionBookingResponse toResponse(SessionBooking booking) {
        EventSession session = booking.getSession();
        Event event = session.getEvent();
        Registration registration = booking.getRegistration();
        return SessionBookingResponse.builder()
                .id(booking.getId())
                .sessionId(session.getId())
                .eventId(event.getId())
                .eventTitle(event.getTitle())
                .eventDate(event.getDate())
                .sessionTitle(session.getTitle())
                .sessionType(session.getType())
                .startTime(session.getStartTime())
                .endTime(session.getEndTime())
                .location(session.getLocation())
                .registrationId(registration.getId())
                .userId(registration.getUserId())
                .bookedAt(booking.getBookedAt())
                .status(booking.getStatus())
                .build();
    }
}
