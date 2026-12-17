package com.campusevents.domain;

public enum EventCategory {
    TECHNICAL("Technical", "primary", "bi-cpu"),
    WORKSHOP("Workshop", "info", "bi-tools"),
    SEMINAR("Seminar", "secondary", "bi-mic"),
    CULTURAL("Cultural", "danger", "bi-music-note-beamed"),
    SPORTS("Sports", "success", "bi-trophy"),
    CLUB("Club Activity", "warning", "bi-people"),
    OTHER("Other", "dark", "bi-stars");

    private final String label;
    private final String color;
    private final String icon;

    EventCategory(String label, String color, String icon) {
        this.label = label;
        this.color = color;
        this.icon = icon;
    }

    public String getLabel() {
        return label;
    }

    /** Bootstrap colour name (kept for any plain Bootstrap usage). */
    public String getColor() {
        return color;
    }

    /** Bootstrap Icons class shown on event covers. */
    public String getIcon() {
        return icon;
    }

    /** CSS class carrying this category's colours, e.g. "cat-technical". */
    public String getCssClass() {
        return "cat-" + name().toLowerCase();
    }
}
