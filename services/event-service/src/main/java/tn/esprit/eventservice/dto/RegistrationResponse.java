package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tn.esprit.eventservice.enums.RegistrationStatus;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegistrationResponse {

    private UUID id;
    private UUID eventId;
    private String userId;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant registeredAt;

    private RegistrationStatus status;
}
