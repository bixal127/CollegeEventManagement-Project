package com.campusevents.dto;

import com.campusevents.domain.Event;
import com.campusevents.domain.EventCategory;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

public class EventForm {

    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd'T'HH:mm";

    @NotBlank(message = "Title is required")
    @Size(max = 150, message = "Title must be at most 150 characters")
    private String title;

    @NotBlank(message = "Description is required")
    @Size(max = 5000, message = "Description must be at most 5000 characters")
    private String description;

    @NotNull(message = "Choose a category")
    private EventCategory category;

    @NotNull(message = "Choose a venue")
    private Long venueId;

    @NotNull(message = "Start time is required")
    @DateTimeFormat(pattern = DATE_TIME_PATTERN)
    private LocalDateTime startTime;

    @NotNull(message = "End time is required")
    @DateTimeFormat(pattern = DATE_TIME_PATTERN)
    private LocalDateTime endTime;

    /** Optional; defaults to the start time. */
    @DateTimeFormat(pattern = DATE_TIME_PATTERN)
    private LocalDateTime registrationDeadline;

    @NotNull(message = "Capacity is required")
    @Min(value = 1, message = "Capacity must be at least 1")
    @Max(value = 10000, message = "Capacity is too large")
    private Integer capacity;

    public static EventForm from(Event event) {
        EventForm form = new EventForm();
        form.title = event.getTitle();
        form.description = event.getDescription();
        form.category = event.getCategory();
        form.venueId = event.getVenue().getId();
        form.startTime = event.getStartTime();
        form.endTime = event.getEndTime();
        form.registrationDeadline = event.getRegistrationDeadline();
        form.capacity = event.getCapacity();
        return form;
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public EventCategory getCategory() { return category; }
    public void setCategory(EventCategory category) { this.category = category; }
    public Long getVenueId() { return venueId; }
    public void setVenueId(Long venueId) { this.venueId = venueId; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }
    public LocalDateTime getRegistrationDeadline() { return registrationDeadline; }
    public void setRegistrationDeadline(LocalDateTime registrationDeadline) { this.registrationDeadline = registrationDeadline; }
    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }
}
