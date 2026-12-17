package com.campusevents.domain;

public enum Role {
    ADMIN("Administrator"),
    FACULTY("Faculty"),
    STUDENT("Student");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Admins and faculty members can create and run events. */
    public boolean canOrganize() {
        return this == ADMIN || this == FACULTY;
    }
}
