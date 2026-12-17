package com.campusevents.web;

import com.campusevents.service.EventService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Controller
public class CalendarController {

    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final EventService eventService;

    public CalendarController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping("/calendar")
    public String calendar() {
        return "calendar";
    }

    /** Feed for FullCalendar: published events overlapping the visible range. */
    @GetMapping("/api/calendar")
    @ResponseBody
    public List<CalendarEntry> feed(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime start,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime end) {
        LocalDateTime from = start.toLocalDateTime();
        LocalDateTime to = end.toLocalDateTime();
        if (to.isAfter(from.plusMonths(3))) {
            to = from.plusMonths(3); // keep the query bounded
        }
        return eventService.publishedBetween(from, to).stream()
                .map(e -> new CalendarEntry(e.getId(), e.getTitle(), ISO.format(e.getStartTime()),
                        ISO.format(e.getEndTime()), "/events/" + e.getId(), e.getCategory().name(),
                        e.getVenue().getName()))
                .toList();
    }

    public record CalendarEntry(Long id, String title, String start, String end, String url,
                                String category, String venue) {
    }
}
