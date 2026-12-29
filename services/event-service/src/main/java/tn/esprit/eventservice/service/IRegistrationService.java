package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.EventResponse;
import tn.esprit.eventservice.dto.PageResponse;
import tn.esprit.eventservice.dto.RegistrationResponse;
import tn.esprit.eventservice.enums.RegistrationStatus;

import java.util.List;
import java.util.UUID;

public interface IRegistrationService {

    EventResponse register(UUID eventId, String userId);

    EventResponse unregister(UUID eventId, String userId);

    PageResponse<RegistrationResponse> getEventRegistrations(
            UUID eventId,
            RegistrationStatus status,
            int page,
            int pageSize
    );

    List<RegistrationResponse> getUserRegistrations(String userId);
}
