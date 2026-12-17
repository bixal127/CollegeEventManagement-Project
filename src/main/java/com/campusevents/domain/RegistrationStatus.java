package com.campusevents.domain;

import java.util.EnumSet;
import java.util.Set;

public enum RegistrationStatus {
    REGISTERED("Registered", "success"),
    WAITLISTED("Waitlisted", "warning"),
    ATTENDED("Attended", "primary"),
    CANCELLED("Cancelled", "secondary");

    /** Registrations that occupy a seat. */
    public static final Set<RegistrationStatus> SEAT_HOLDING = EnumSet.of(REGISTERED, ATTENDED);

    /** Registrations that are still "active" for the user (should be told about changes). */
    public static final Set<RegistrationStatus> ACTIVE = EnumSet.of(REGISTERED, WAITLISTED, ATTENDED);

    private final String label;
    private final String color;

    RegistrationStatus(String label, String color) {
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
