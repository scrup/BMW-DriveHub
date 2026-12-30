package tn.esprit.eventservice.config;

import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.List;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static tn.esprit.eventservice.config.EventAccessPolicy.Access.*;

final class EventAccessPolicy {
    enum Access { PUBLIC, OPTIONAL, CUSTOMER, ADMIN, CALENDAR, CALENDAR_EXPORT }

    record Route(HttpMethod method, String path, Access access) {}

    private static final String EVENT = "/events/{eventId}";
    private static final String SESSION = "/sessions/{sessionId}";
    static final List<Route> ROUTES = List.of(
            route(GET, "/events/calendar", CALENDAR),
            route(GET, "/calendar/export.ics", CALENDAR_EXPORT),
            route(GET, "/events/recommendations", OPTIONAL),
            route(GET, "/events/trending", PUBLIC),
            route(GET, "/events", PUBLIC),
            route(GET, EVENT, PUBLIC),
            route(GET, EVENT + "/calendar.ics", PUBLIC),
            route(GET, EVENT + "/similar", PUBLIC),
            route(GET, EVENT + "/favorites/count", PUBLIC),
            route(GET, EVENT + "/feedback", PUBLIC),
            route(GET, EVENT + "/feedback/summary", PUBLIC),
            route(GET, EVENT + "/sessions", OPTIONAL),
            route(GET, SESSION, OPTIONAL),
            route(POST, EVENT + "/register", CUSTOMER),
            route(POST, EVENT + "/unregister", CUSTOMER),
            route(GET, "/registrations/me", CUSTOMER),
            route(GET, EVENT + "/tickets/me", CUSTOMER),
            route(GET, "/tickets/me", CUSTOMER),
            route(GET, "/tickets/{ticketId}/qr-code", CUSTOMER),
            route(GET, "/tickets/{ticketId}/pdf", CUSTOMER),
            route(POST, EVENT + "/waiting-list", CUSTOMER),
            route(POST, EVENT + "/waiting-list/accept", CUSTOMER),
            route(POST, EVENT + "/waiting-list/decline", CUSTOMER),
            route(GET, EVENT + "/waiting-list/me", CUSTOMER),
            route(DELETE, EVENT + "/waiting-list/me", CUSTOMER),
            route(GET, "/waiting-list/me", CUSTOMER),
            route(POST, EVENT + "/favorites", CUSTOMER),
            route(GET, EVENT + "/favorites/me", CUSTOMER),
            route(DELETE, EVENT + "/favorites/me", CUSTOMER),
            route(GET, "/favorites/me", CUSTOMER),
            route(GET, "/favorites/me/ids", CUSTOMER),
            route(POST, EVENT + "/feedback", CUSTOMER),
            route(GET, EVENT + "/feedback/me", CUSTOMER),
            route(PUT, EVENT + "/feedback/me", CUSTOMER),
            route(DELETE, EVENT + "/feedback/me", CUSTOMER),
            route(GET, EVENT + "/feedback/eligibility", CUSTOMER),
            route(GET, "/feedback/me", CUSTOMER),
            route(GET, "/recommendations/preferences/me", CUSTOMER),
            route(POST, SESSION + "/book", CUSTOMER),
            route(POST, SESSION + "/unbook", CUSTOMER),
            route(GET, EVENT + "/sessions/me", CUSTOMER),
            route(GET, "/session-bookings/me", CUSTOMER),
            route(GET, "/notifications/me", CUSTOMER),
            route(GET, "/notifications/me/unread-count", CUSTOMER),
            route(PATCH, "/notifications/{notificationId}/read", CUSTOMER),
            route(PATCH, "/notifications/me/read-all", CUSTOMER),
            route(DELETE, "/notifications/{notificationId}", CUSTOMER),
            route(DELETE, "/notifications/me/read", CUSTOMER)
    );

    private EventAccessPolicy() {}

    private static Route route(HttpMethod method, String path, Access access) {
        return new Route(method, "/api/v1" + path, access);
    }

    static Access forOperation(HttpMethod method, String path) {
        var target = PathContainer.parsePath(path);
        return ROUTES.stream()
                .filter(route -> route.method().equals(method))
                .filter(route -> PathPatternParser.defaultInstance.parse(route.path()).matches(target))
                .map(Route::access)
                .findFirst()
                .orElse(ADMIN);
    }
}
