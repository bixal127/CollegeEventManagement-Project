package com.campusevents.dto;

import com.campusevents.domain.Venue;
import jakarta.validation.constraints.*;

public class VenueForm {

    @NotBlank(message = "Name is required")
    @Size(max = 100, message = "Name must be at most 100 characters")
    private String name;

    @Size(max = 200, message = "Location must be at most 200 characters")
    private String location;

    @NotNull(message = "Capacity is required")
    @Min(value = 1, message = "Capacity must be at least 1")
    @Max(value = 10000, message = "Capacity is too large")
    private Integer capacity;

    public static VenueForm from(Venue venue) {
        VenueForm form = new VenueForm();
        form.name = venue.getName();
        form.location = venue.getLocation();
        form.capacity = venue.getCapacity();
        return form;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }
}
