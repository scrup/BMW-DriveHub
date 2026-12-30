package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.EventSessionRequest;
import tn.esprit.eventservice.dto.EventSessionResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.SessionBookingResponse;
import tn.esprit.eventservice.enums.SessionBookingStatus;

import java.util.List;
import java.util.UUID;

public interface IEventSessionService {

    EventSessionResponse createSession(UUID eventId, EventSessionRequest request);

    EventSessionResponse updateSession(UUID sessionId, EventSessionRequest request);

    void deleteSession(UUID sessionId);

    EventSessionResponse cancelSession(UUID sessionId);

    PageResponse<SessionBookingResponse> getSessionBookings(
            UUID sessionId,
            SessionBookingStatus status,
            int page,
            int pageSize
    );

    List<EventSessionResponse> getEventSessions(UUID eventId, String userId);

    EventSessionResponse getSessionById(UUID sessionId, String userId);

    EventSessionResponse bookSession(UUID sessionId, String userId);

    EventSessionResponse unbookSession(UUID sessionId, String userId);

    List<SessionBookingResponse> getMyEventProgram(UUID eventId, String userId);

    List<SessionBookingResponse> getMySessionBookings(String userId);
}
