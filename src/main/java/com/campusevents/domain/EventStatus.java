package com.campusevents.domain;

import java.util.EnumSet;
import java.util.Set;

public enum EventStatus {
    PENDING_APPROVAL("Pending approval", "warning"),
    PUBLISHED("Published", "success"),
    REJECTED("Rejected", "danger"),
    CANCELLED("Cancelled", "secondary");

    /** Statuses that hold a venue booking and therefore take part in clash detection. */
    public static final Set<EventStatus> BOOKING_STATUSES = EnumSet.of(PENDING_APPROVAL, PUBLISHED);

    private final String label;
    private final String color;

    EventStatus(String label, String color) {
        this.label = label;
        this.color = color;
    }

    public String getLabel() {
        return label;
    }

    public String getColor() {
        return color;
    }
}
