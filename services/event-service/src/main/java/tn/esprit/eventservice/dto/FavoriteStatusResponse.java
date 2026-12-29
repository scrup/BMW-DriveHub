package tn.esprit.eventservice.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FavoriteStatusResponse {

    private UUID eventId;
    private boolean favorited;
    private UUID favoriteId;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Instant createdAt;
}
