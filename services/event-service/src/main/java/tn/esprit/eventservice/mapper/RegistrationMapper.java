package tn.esprit.eventservice.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.eventservice.dto.RegistrationResponse;
import tn.esprit.eventservice.entity.Registration;

import java.util.Objects;
import java.util.UUID;

@Component
public class RegistrationMapper {

    public RegistrationResponse toResponse(Registration registration) {
        Objects.requireNonNull(registration, "Registration must not be null");

        UUID eventId = registration.getEvent() != null ? registration.getEvent().getId() : null;

        return RegistrationResponse.builder()
                .id(registration.getId())
                .eventId(eventId)
                .userId(registration.getUserId())
                .registeredAt(registration.getRegisteredAt())
                .status(registration.getStatus())
                .build();
    }
}
