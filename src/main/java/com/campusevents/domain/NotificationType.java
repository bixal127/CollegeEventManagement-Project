package com.campusevents.domain;

public enum NotificationType {
    EVENT_PUBLISHED("bi-megaphone"),
    EVENT_SUBMITTED("bi-inbox"),
    EVENT_APPROVED("bi-check-circle"),
    EVENT_REJECTED("bi-x-circle"),
    EVENT_UPDATED("bi-pencil-square"),
    EVENT_CANCELLED("bi-calendar-x"),
    REGISTRATION_CONFIRMED("bi-ticket-perforated"),
    WAITLISTED("bi-hourglass-split"),
    WAITLIST_PROMOTED("bi-arrow-up-circle"),
    REMINDER("bi-alarm");

    private final String icon;

    NotificationType(String icon) {
        this.icon = icon;
    }

    /** Bootstrap Icons class. */
    public String getIcon() {
        return icon;
    }
}
