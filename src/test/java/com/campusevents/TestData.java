package com.campusevents;

import com.campusevents.domain.*;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

/** Builders for entities with ids, for unit tests. */
public final class TestData {

    private TestData() {
    }

    public static User user(long id, Role role) {
        User user = new User("User " + id, "user" + id + "@campus.edu", "hash", role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    public static Venue venue(long id, int capacity) {
        Venue venue = new Venue("Venue " + id, "Block " + id, capacity);
        ReflectionTestUtils.setField(venue, "id", id);
        return venue;
    }

    public static Event event(long id, User creator, Venue venue, LocalDateTime start, int capacity) {
        Event event = new Event();
        ReflectionTestUtils.setField(event, "id", id);
        event.setTitle("Event " + id);
        event.setDescription("Description");
        event.setCategory(EventCategory.TECHNICAL);
        event.setVenue(venue);
        event.setStartTime(start);
        event.setEndTime(start.plusHours(2));
        event.setRegistrationDeadline(start);
        event.setCapacity(capacity);
        event.setStatus(EventStatus.PUBLISHED);
        event.setCreatedBy(creator);
        return event;
    }

    public static Registration registration(long id, Event event, User user, RegistrationStatus status, LocalDateTime at) {
        Registration registration = new Registration(event, user);
        ReflectionTestUtils.setField(registration, "id", id);
        registration.setRegisteredAt(at);
        switch (status) {
            case REGISTERED -> registration.confirmSeat();
            case WAITLISTED -> registration.waitlist();
            case CANCELLED -> registration.cancel();
            case ATTENDED -> {
                registration.confirmSeat();
                registration.markAttended(at);
            }
        }
        return registration;
    }
}
