package com.campusevents.domain;

public enum EventCategory {
    TECHNICAL("Technical", "primary"),
    WORKSHOP("Workshop", "info"),
    SEMINAR("Seminar", "secondary"),
    CULTURAL("Cultural", "danger"),
    SPORTS("Sports", "success"),
    CLUB("Club Activity", "warning"),
    OTHER("Other", "dark");

    private final String label;
    private final String color;

    EventCategory(String label, String color) {
        this.label = label;
        this.color = color;
    }

    public String getLabel() {
        return label;
    }

    /** Bootstrap colour name used for badges. */
    public String getColor() {
        return color;
    }
}
