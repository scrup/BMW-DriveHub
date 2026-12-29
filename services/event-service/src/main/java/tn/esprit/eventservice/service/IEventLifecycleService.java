package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.EventHistoryResponse;
import tn.esprit.eventservice.dto.EventImpactResponse;
import tn.esprit.eventservice.dto.EventLifecycleRequest;
import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.RescheduleEventRequest;

import java.util.List;
import java.util.UUID;

public interface IEventLifecycleService {

    EventResponse cancelEvent(UUID eventId, EventLifecycleRequest request);

    EventResponse postponeEvent(UUID eventId, EventLifecycleRequest request);

    EventResponse rescheduleEvent(UUID eventId, RescheduleEventRequest request);

    List<EventHistoryResponse> getEventHistory(UUID eventId);

    EventImpactResponse getEventImpact(UUID eventId);
}
