package com.campusevents.service;

import com.campusevents.domain.*;
import com.campusevents.dto.DashboardStats;
import com.campusevents.dto.DashboardStats.PopularEvent;
import com.campusevents.dto.DashboardStats.RatedEvent;
import com.campusevents.repository.EventRepository;
import com.campusevents.repository.FeedbackRepository;
import com.campusevents.repository.RegistrationRepository;
import com.campusevents.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class ReportService {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter CSV_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final FeedbackRepository feedbackRepository;
    private final Clock clock;

    public ReportService(UserRepository userRepository, EventRepository eventRepository,
                         RegistrationRepository registrationRepository, FeedbackRepository feedbackRepository,
                         Clock clock) {
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.feedbackRepository = feedbackRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardStats dashboard() {
        LocalDateTime now = LocalDateTime.now(clock);

        // Attendance rate: of the seats held for events that have finished, how many people showed up?
        long attendedFinished = registrationRepository.countForFinishedEvents(
                EnumSet.of(RegistrationStatus.ATTENDED), now);
        long heldFinished = registrationRepository.countForFinishedEvents(RegistrationStatus.SEAT_HOLDING, now);
        Double attendanceRate = heldFinished == 0 ? null : attendedFinished * 100.0 / heldFinished;

        Map<String, Long> byCategory = new LinkedHashMap<>();
        for (EventCategory category : EventCategory.values()) {
            byCategory.put(category.getLabel(), 0L);
        }
        for (Object[] row : registrationRepository.countByCategory(RegistrationStatus.SEAT_HOLDING)) {
            byCategory.put(((EventCategory) row[0]).getLabel(), (Long) row[1]);
        }

        // Published events per month, from 5 months ago to 6 months ahead
        YearMonth first = YearMonth.from(now).minusMonths(5);
        Map<String, Long> perMonth = new LinkedHashMap<>();
        for (int i = 0; i < 12; i++) {
            perMonth.put(first.plusMonths(i).format(MONTH), 0L);
        }
        for (LocalDateTime start : eventRepository.findStartTimesSince(EventStatus.PUBLISHED, first.atDay(1).atStartOfDay())) {
            perMonth.computeIfPresent(YearMonth.from(start).format(MONTH), (k, v) -> v + 1);
        }

        List<PopularEvent> popular = registrationRepository
                .findMostPopularEvents(RegistrationStatus.SEAT_HOLDING, PageRequest.of(0, 5)).stream()
                .map(r -> new PopularEvent((Long) r[0], (String) r[1], (Integer) r[2], (Long) r[3]))
                .toList();

        List<RatedEvent> topRated = feedbackRepository.findTopRatedEvents(PageRequest.of(0, 5)).stream()
                .map(r -> new RatedEvent((Long) r[0], (String) r[1], ((Number) r[2]).doubleValue(), (Long) r[3]))
                .toList();

        return new DashboardStats(
                userRepository.count(),
                userRepository.countByRole(Role.STUDENT),
                userRepository.countByRole(Role.FACULTY),
                eventRepository.countByStatus(EventStatus.PUBLISHED),
                eventRepository.countByStatus(EventStatus.PENDING_APPROVAL),
                eventRepository.countByStatus(EventStatus.CANCELLED),
                registrationRepository.countByStatus(RegistrationStatus.REGISTERED),
                registrationRepository.countByStatus(RegistrationStatus.WAITLISTED),
                registrationRepository.countByStatus(RegistrationStatus.ATTENDED),
                attendanceRate,
                feedbackRepository.overallAverageRating(),
                byCategory,
                perMonth,
                popular,
                topRated);
    }

    /** One row per event with its registration and feedback numbers. */
    @Transactional(readOnly = true)
    public String eventsCsv() {
        List<Event> events = new ArrayList<>(eventRepository.findAll());
        events.sort(Comparator.comparing(Event::getStartTime).reversed());
        StringBuilder csv = new StringBuilder(
                "id,title,category,status,venue,start,end,capacity,registered,waitlisted,attended,avg_rating,organiser\n");
        for (Event e : events) {
            Double rating = feedbackRepository.averageRating(e.getId());
            csv.append(e.getId()).append(',')
                    .append(escape(e.getTitle())).append(',')
                    .append(e.getCategory().getLabel()).append(',')
                    .append(e.getStatus().getLabel()).append(',')
                    .append(escape(e.getVenue().getName())).append(',')
                    .append(CSV_DATE.format(e.getStartTime())).append(',')
                    .append(CSV_DATE.format(e.getEndTime())).append(',')
                    .append(e.getCapacity()).append(',')
                    .append(registrationRepository.countByEventIdAndStatus(e.getId(), RegistrationStatus.REGISTERED)).append(',')
                    .append(registrationRepository.countByEventIdAndStatus(e.getId(), RegistrationStatus.WAITLISTED)).append(',')
                    .append(registrationRepository.countByEventIdAndStatus(e.getId(), RegistrationStatus.ATTENDED)).append(',')
                    .append(rating == null ? "" : String.format(Locale.ROOT, "%.2f", rating)).append(',')
                    .append(escape(e.getCreatedBy().getFullName())).append('\n');
        }
        return csv.toString();
    }

    public String participantsCsv(List<Registration> registrations) {
        StringBuilder csv = new StringBuilder("name,email,department,phone,status,registered_at,checked_in_at\n");
        for (Registration r : registrations) {
            User u = r.getUser();
            csv.append(escape(u.getFullName())).append(',')
                    .append(escape(u.getEmail())).append(',')
                    .append(escape(u.getDepartment())).append(',')
                    .append(escape(u.getPhone())).append(',')
                    .append(r.getStatus().getLabel()).append(',')
                    .append(CSV_DATE.format(r.getRegisteredAt())).append(',')
                    .append(r.getCheckedInAt() == null ? "" : CSV_DATE.format(r.getCheckedInAt())).append('\n');
        }
        return csv.toString();
    }

    /** Quotes a CSV value and neutralises spreadsheet formula injection (=, +, -, @). */
    static String escape(String value) {
        if (value == null) {
            return "";
        }
        String v = value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
