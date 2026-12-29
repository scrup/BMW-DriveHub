package tn.esprit.eventservice.repository;

import org.springframework.data.jpa.domain.Specification;
import tn.esprit.eventservice.entity.Notification;
import tn.esprit.eventservice.enums.NotificationType;

public final class NotificationSpecifications {

    private NotificationSpecifications() {
    }

    public static Specification<Notification> forUser(String userId, Boolean read, NotificationType type) {
        return (root, query, cb) -> {
            var predicates = cb.conjunction();
            predicates = cb.and(predicates, cb.equal(root.get("userId"), userId));
            if (Boolean.TRUE.equals(read)) {
                predicates = cb.and(predicates, cb.isNotNull(root.get("readAt")));
            } else if (Boolean.FALSE.equals(read)) {
                predicates = cb.and(predicates, cb.isNull(root.get("readAt")));
            }
            if (type != null) {
                predicates = cb.and(predicates, cb.equal(root.get("type"), type));
            }
            return predicates;
        };
    }
}
