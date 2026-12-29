package tn.esprit.eventservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.eventservice.entity.Event;
import tn.esprit.eventservice.entity.Ticket;
import tn.esprit.eventservice.enums.EventStatus;
import tn.esprit.eventservice.enums.NotificationType;
import tn.esprit.eventservice.enums.RegistrationStatus;
import tn.esprit.eventservice.repository.EventFeedbackRepository;
import tn.esprit.eventservice.repository.EventRepository;
import tn.esprit.eventservice.repository.RegistrationRepository;
import tn.esprit.eventservice.repository.TicketRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationReminderScheduler {

    private static final Pattern TIME_RANGE_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d)\\s*[–-]\\s*([01]\\d|2[0-3]):([0-5]\\d)$");

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final TicketRepository ticketRepository;
    private final EventFeedbackRepository eventFeedbackRepository;
    private final INotificationPublisher notificationPublisher;

    @Value("${event.timezone:Africa/Tunis}")
    private String timezone = "Africa/Tunis";

    @Value("${event.notifications.reminder-scheduler-enabled:true}")
    private boolean schedulerEnabled = true;

    @Value("${event.notifications.reminder-24h-hours:24}")
    private long reminder24hHours = 24L;

    @Value("${event.notifications.reminder-1h-hours:1}")
    private long reminder1hHours = 1L;

    private Clock clock;

    @Scheduled(fixedDelayString = "${event.notifications.reminder-check-ms:60000}")
    @Transactional(readOnly = true)
    public void processRemindersAndFeedbackInvitations() {
        if (!schedulerEnabled) {
            return;
        }
        runNow();
    }

    @Transactional(readOnly = true)
    public void runNow() {
        ZonedDateTime now = currentDateTime();
        Instant nowInstant = now.toInstant();
        LocalDate today = now.toLocalDate();

        // Check upcoming/active events within [-3 days, +2 days] for reminders and feedback invitations.
        List<Event> windowEvents = eventRepository.findByDateBetweenOrderByDateAscIdAsc(
                today.minusDays(3), today.plusDays(2)
        );

        for (Event event : windowEvents) {
            if (event.getStatus() == EventStatus.CANCELLED || event.getStatus() == EventStatus.POSTPONED) {
                continue;
            }

            ParsedRange range = parseTimeRange(event.getTimeRange());
            if (range == null) {
                continue;
            }

            ZoneId zone = ZoneId.of(timezone);
            Instant startInstant = event.getDate().atTime(range.start()).atZone(zone).toInstant();
            Instant endInstant = event.getDate().atTime(range.end()).atZone(zone).toInstant();

            // 1. 24h and 1h reminders before start
            if (startInstant.isAfter(nowInstant)) {
                Duration untilStart = Duration.between(nowInstant, startInstant);
                long minutesUntil = untilStart.toMinutes();

                if (minutesUntil <= reminder24hHours * 60 && minutesUntil > reminder1hHours * 60) {
                    sendReminders(event, NotificationType.EVENT_REMINDER_24H, "REMINDER_24H",
                            "Event tomorrow: " + event.getTitle(),
                            "Reminder: " + event.getTitle() + " starts in less than " + reminder24hHours + " hours at " + event.getLocation() + ".");
                }
                if (minutesUntil <= reminder1hHours * 60) {
                    sendReminders(event, NotificationType.EVENT_REMINDER_1H, "REMINDER_1H",
                            "Event starting soon: " + event.getTitle(),
                            "Reminder: " + event.getTitle() + " starts in less than " + reminder1hHours + " hour at " + event.getLocation() + ".");
                }
            }

            // 2. Post-event feedback invitation for checked-in attendees
            if (event.getStatus() == EventStatus.COMPLETED || !nowInstant.isBefore(endInstant)) {
                sendFeedbackInvitations(event);
            }
        }
    }

    private void sendReminders(Event event, NotificationType type, String keyPrefix, String title, String message) {
        List<String> userIds = registrationRepository.findConfirmedUserIdsByEventId(event.getId());
        for (String userId : userIds) {
            notificationPublisher.publish(new NotificationCommand(
                    userId,
                    event.getId(),
                    type,
                    title,
                    message,
                    "/events/" + event.getId(),
                    keyPrefix + ":" + event.getId() + ":" + event.getDate() + ":" + userId
            ));
        }
    }

    private void sendFeedbackInvitations(Event event) {
        List<Ticket> tickets = ticketRepository.findByRegistrationEventId(event.getId());
        for (Ticket ticket : tickets) {
            if (!Boolean.TRUE.equals(ticket.getUsed())) {
                continue;
            }
            if (ticket.getRegistration().getStatus() != RegistrationStatus.CONFIRMED) {
                continue;
            }
            String userId = ticket.getRegistration().getUserId();
            if (eventFeedbackRepository.findByRegistrationId(ticket.getRegistration().getId()).isPresent()) {
                continue;
            }
            notificationPublisher.publish(new NotificationCommand(
                    userId,
                    event.getId(),
                    NotificationType.FEEDBACK_INVITATION,
                    "Share your feedback: " + event.getTitle(),
                    "Thank you for attending " + event.getTitle() + ". Please rate your experience!",
                    "/events/" + event.getId() + "/feedback",
                    "FEEDBACK_INVITE:" + event.getId() + ":" + userId
            ));
        }
    }

    private ParsedRange parseTimeRange(String raw) {
        if (raw == null) {
            return null;
        }
        Matcher matcher = TIME_RANGE_PATTERN.matcher(raw.trim());
        if (!matcher.matches()) {
            return null;
        }
        return new ParsedRange(
                LocalTime.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2))),
                LocalTime.of(Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)))
        );
    }

    private ZonedDateTime currentDateTime() {
        ZoneId zoneId = ZoneId.of(timezone);
        return clock != null ? ZonedDateTime.now(clock).withZoneSameInstant(zoneId) : ZonedDateTime.now(zoneId);
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }

    private record ParsedRange(LocalTime start, LocalTime end) {
    }
}
