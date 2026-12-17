package com.campusevents.dto;

import java.util.List;
import java.util.Map;

/** Everything the admin dashboard shows. */
public record DashboardStats(
        long totalUsers,
        long students,
        long faculty,
        long publishedEvents,
        long pendingEvents,
        long cancelledEvents,
        long activeRegistrations,
        long waitlisted,
        long attended,
        Double attendanceRate,
        Double averageRating,
        Map<String, Long> registrationsByCategory,
        Map<String, Long> eventsPerMonth,
        List<PopularEvent> popularEvents,
        List<RatedEvent> topRatedEvents) {

    public record PopularEvent(Long id, String title, int capacity, long registrations) {
        public int fillPercent() {
            return capacity == 0 ? 0 : (int) Math.min(100, Math.round(registrations * 100.0 / capacity));
        }
    }

    public record RatedEvent(Long id, String title, double averageRating, long reviews) {
    }
}
