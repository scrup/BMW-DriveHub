package tn.esprit.eventservice.repository;

import org.springframework.data.jpa.domain.Specification;
import tn.esprit.eventservice.entity.EventFeedback;
import tn.esprit.eventservice.enums.FeedbackStatus;
import tn.esprit.eventservice.enums.SentimentType;

import java.time.Instant;
import java.util.UUID;

public final class EventFeedbackSpecifications {

    private EventFeedbackSpecifications() {
    }

    public static Specification<EventFeedback> withFilters(
            UUID eventId,
            Integer rating,
            SentimentType sentiment,
            FeedbackStatus status,
            Instant fromInstant,
            Instant toInstant
    ) {
        return (root, query, cb) -> {
            var predicates = cb.conjunction();
            predicates = cb.and(predicates, cb.equal(root.get("registration").get("event").get("id"), eventId));

            if (rating != null) {
                predicates = cb.and(predicates, cb.equal(root.get("overallRating"), rating));
            }
            if (sentiment != null) {
                predicates = cb.and(predicates, cb.equal(root.get("sentiment"), sentiment));
            }
            if (status != null) {
                predicates = cb.and(predicates, cb.equal(root.get("status"), status));
            }
            if (fromInstant != null) {
                predicates = cb.and(predicates, cb.greaterThanOrEqualTo(root.get("createdAt"), fromInstant));
            }
            if (toInstant != null) {
                predicates = cb.and(predicates, cb.lessThanOrEqualTo(root.get("createdAt"), toInstant));
            }
            return predicates;
        };
    }
}
