package com.campusevents.service;

import com.campusevents.domain.*;
import com.campusevents.dto.EventForm;
import com.campusevents.exception.BusinessException;
import com.campusevents.exception.ForbiddenException;
import com.campusevents.repository.EventRepository;
import com.campusevents.repository.RegistrationRepository;
import com.campusevents.repository.UserRepository;
import com.campusevents.repository.VenueRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static com.campusevents.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EventServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Mock EventRepository eventRepository;
    @Mock VenueRepository venueRepository;
    @Mock UserRepository userRepository;
    @Mock RegistrationRepository registrationRepository;
    @Mock RegistrationService registrationService;
    @Mock NotificationService notificationService;

    EventService service;
    User admin;
    User faculty;
    User student;
    Venue hall;

    @BeforeEach
    void setUp() {
        ZoneId zone = ZoneId.of("UTC");
        Clock clock = Clock.fixed(NOW.atZone(zone).toInstant(), zone);
        service = new EventService(eventRepository, venueRepository, userRepository, registrationRepository,
                registrationService, notificationService, clock);
        admin = user(1, Role.ADMIN);
        faculty = user(2, Role.FACULTY);
        student = user(3, Role.STUDENT);
        hall = venue(7, 80);
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.findById(2L)).thenReturn(Optional.of(faculty));
        when(userRepository.findById(3L)).thenReturn(Optional.of(student));
        when(venueRepository.findById(7L)).thenReturn(Optional.of(hall));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private EventForm form(LocalDateTime start, int capacity) {
        EventForm form = new EventForm();
        form.setTitle("  Java Meetup ");
        form.setDescription("Talks and pizza");
        form.setCategory(EventCategory.TECHNICAL);
        form.setVenueId(7L);
        form.setStartTime(start);
        form.setEndTime(start.plusHours(2));
        form.setCapacity(capacity);
        return form;
    }

    @Test
    void facultyEventsNeedApproval() {
        Event event = service.create(form(NOW.plusDays(3), 50), 2L);

        assertThat(event.getStatus()).isEqualTo(EventStatus.PENDING_APPROVAL);
        assertThat(event.getTitle()).isEqualTo("Java Meetup");
        assertThat(event.getRegistrationDeadline()).isEqualTo(event.getStartTime());
    }

    @Test
    void adminEventsArePublishedImmediately() {
        Event event = service.create(form(NOW.plusDays(3), 50), 1L);

        assertThat(event.getStatus()).isEqualTo(EventStatus.PUBLISHED);
        verify(notificationService).notifyAll(anyList(), eq(event), eq(NotificationType.EVENT_PUBLISHED),
                anyString(), anyString(), eq(false));
    }

    @Test
    void studentsCannotCreateEvents() {
        assertThatThrownBy(() -> service.create(form(NOW.plusDays(3), 50), 3L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void refusesADoubleBookedVenue() {
        Event existing = event(99, faculty, hall, NOW.plusDays(3).plusHours(1), 40);
        when(eventRepository.findClashes(eq(7L), any(), any(), isNull(), eq(EventStatus.BOOKING_STATUSES)))
                .thenReturn(List.of(existing));

        assertThatThrownBy(() -> service.create(form(NOW.plusDays(3), 50), 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already booked")
                .hasMessageContaining(existing.getTitle());
        verify(eventRepository, never()).save(any());
    }

    @Test
    void capacityCannotExceedTheVenue() {
        assertThatThrownBy(() -> service.create(form(NOW.plusDays(3), 81), 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("can hold (80)");
    }

    @Test
    void eventsMustStartInTheFuture() {
        assertThatThrownBy(() -> service.create(form(NOW.minusHours(1), 50), 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("future");
    }

    @Test
    void movingAPublishedEventNotifiesAttendeesAndResetsTheReminder() {
        Event event = event(20, faculty, hall, NOW.plusDays(3), 50);
        event.setReminderSent(true);
        when(eventRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(event));
        User attendee = user(4, Role.STUDENT);
        when(registrationRepository.findAllByEventIdAndStatusInOrderByStatusAscRegisteredAtAsc(eq(20L), any()))
                .thenReturn(List.of(registration(1, event, attendee, RegistrationStatus.REGISTERED, NOW)));

        service.update(20L, form(NOW.plusDays(4), 50), 2L);

        assertThat(event.getStartTime()).isEqualTo(NOW.plusDays(4));
        assertThat(event.isReminderSent()).isFalse();
        verify(notificationService).notifyAll(eq(List.of(attendee)), eq(event), eq(NotificationType.EVENT_UPDATED),
                anyString(), contains("New time"), eq(true));
    }

    @Test
    void capacityCannotDropBelowSeatsAlreadyTaken() {
        Event event = event(20, faculty, hall, NOW.plusDays(3), 50);
        when(eventRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(event));
        when(registrationRepository.countByEventIdAndStatusIn(eq(20L), any())).thenReturn(30L);

        assertThatThrownBy(() -> service.update(20L, form(NOW.plusDays(3), 20), 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("30 people already registered");
    }

    @Test
    void facultyCannotEditSomeoneElsesEvent() {
        User otherFaculty = user(5, Role.FACULTY);
        when(userRepository.findById(5L)).thenReturn(Optional.of(otherFaculty));
        Event event = event(20, faculty, hall, NOW.plusDays(3), 50);
        when(eventRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> service.update(20L, form(NOW.plusDays(3), 50), 5L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void rejectionNeedsAReason() {
        assertThatThrownBy(() -> service.reject(20L, 1L, "  "))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("reason");
    }
}
