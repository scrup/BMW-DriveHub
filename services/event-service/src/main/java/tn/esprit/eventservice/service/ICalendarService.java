package tn.esprit.eventservice.service;

import tn.esprit.eventservice.dto.CalendarConflictRequest;
import tn.esprit.eventservice.dto.CalendarConflictResponse;
import tn.esprit.eventservice.dto.CalendarEventResponse;
import tn.esprit.eventservice.enums.CalendarScope;
import tn.esprit.eventservice.enums.EventCategory;
import tn.esprit.eventservice.enums.EventStatus;

import java.time.LocalDate;
import java.util.List;

public interface ICalendarService {

    List<CalendarEventResponse> getCalendarEvents(
            LocalDate startDate,
            LocalDate endDate,
            EventCategory category,
            EventStatus status,
            String search,
            CalendarScope scope,
            String userId
    );

    CalendarConflictResponse detectConflicts(CalendarConflictRequest request);
}
