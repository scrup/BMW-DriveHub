package tn.esprit.eventservice.repository;

import org.springframework.data.jpa.domain.Specification;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class EventSpecifications {

    private EventSpecifications() {
    }

    public static Specification<Event> hasCategory(EventCategory category) {
        return (root, query, cb) -> cb.equal(root.get("category"), category);
    }

    public static Specification<Event> hasStatus(EventStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Event> hasDate(LocalDate date) {
        return (root, query, cb) -> cb.equal(root.get("date"), date);
    }

    public static Specification<Event> matchesSearch(String search) {
        String normalized = search.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        String pattern = "%" + normalized + "%";

        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("title")), pattern, '\\'),
                cb.like(cb.lower(root.get("city")), pattern, '\\'),
                cb.like(cb.lower(root.get("location")), pattern, '\\')
        );
    }

    public static Specification<Event> withFilters(
            EventCategory category,
            EventStatus status,
            LocalDate date,
            String search
    ) {
        List<Specification<Event>> specs = new ArrayList<>();
        if (category != null) {
            specs.add(hasCategory(category));
        }
        if (status != null) {
            specs.add(hasStatus(status));
        }
        if (date != null) {
            specs.add(hasDate(date));
        }
        if (search != null && !search.isBlank()) {
            specs.add(matchesSearch(search));
        }
        return Specification.allOf(specs);
    }
}
