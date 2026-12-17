package com.campusevents.service;

import com.campusevents.domain.*;
import com.campusevents.exception.BusinessException;
import com.campusevents.repository.EventRepository;
import com.campusevents.repository.RegistrationRepository;
import com.campusevents.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static com.campusevents.TestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 9, 0);
    private static final ZoneId ZONE = ZoneId.of("UTC");

    @Mock RegistrationRepository registrationRepository;
    @Mock EventRepository eventRepository;
    @Mock UserRepository userRepository;
    @Mock NotificationService notificationService;

    RegistrationService service;
    User organiser;
    User student;
    Event event;

    @BeforeEach
    void setUp() {
        service = serviceAt(NOW);
        organiser = user(1, Role.FACULTY);
        student = user(2, Role.STUDENT);
        event = event(10, organiser, venue(1, 100), NOW.plusDays(2), 2);
    }

    private RegistrationService serviceAt(LocalDateTime time) {
        Clock clock = Clock.fixed(time.atZone(ZONE).toInstant(), ZONE);
        return new RegistrationService(registrationRepository, eventRepository, userRepository, notificationService, clock);
    }

    @Test
    void registersWithTicketWhenSeatsAreFree() {
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(2L)).thenReturn(Optional.of(student));
        when(registrationRepository.findByEventIdAndUserId(10L, 2L)).thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatusIn(eq(10L), any())).thenReturn(1L);

        Registration result = service.register(10L, 2L);

        assertThat(result.getStatus()).isEqualTo(RegistrationStatus.REGISTERED);
        assertThat(result.getQrToken()).hasSize(32);
        verify(notificationService).notify(eq(student), eq(event), eq(NotificationType.REGISTRATION_CONFIRMED),
                anyString(), anyString(), eq(true));
    }

    @Test
    void joinsWaitlistWhenEventIsFull() {
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(2L)).thenReturn(Optional.of(student));
        when(registrationRepository.findByEventIdAndUserId(10L, 2L)).thenReturn(Optional.empty());
        when(registrationRepository.countByEventIdAndStatusIn(eq(10L), any())).thenReturn(2L);

        Registration result = service.register(10L, 2L);

        assertThat(result.getStatus()).isEqualTo(RegistrationStatus.WAITLISTED);
        assertThat(result.getQrToken()).isNull();
        verify(notificationService).notify(eq(student), eq(event), eq(NotificationType.WAITLISTED),
                anyString(), anyString(), eq(true));
    }

    @Test
    void rejectsDuplicateRegistration() {
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        when(userRepository.findById(2L)).thenReturn(Optional.of(student));
        when(registrationRepository.findByEventIdAndUserId(10L, 2L))
                .thenReturn(Optional.of(registration(5, event, student, RegistrationStatus.REGISTERED, NOW)));

        assertThatThrownBy(() -> service.register(10L, 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already registered");
    }

    @Test
    void rejectsRegistrationAfterDeadline() {
        event.setRegistrationDeadline(NOW.minusHours(1));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> service.register(10L, 2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("closed");
        verifyNoInteractions(registrationRepository);
    }

    @Test
    void cancellingASeatPromotesTheFirstPersonOnTheWaitlist() {
        User waiting = user(3, Role.STUDENT);
        Registration mine = registration(5, event, student, RegistrationStatus.REGISTERED, NOW.minusDays(1));
        Registration next = registration(6, event, waiting, RegistrationStatus.WAITLISTED, NOW.minusHours(5));

        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(10L, 2L)).thenReturn(Optional.of(mine));
        when(registrationRepository.countByEventIdAndStatusIn(eq(10L), any())).thenReturn(1L);
        when(registrationRepository.findFirstByEventIdAndStatusOrderByRegisteredAtAscIdAsc(10L, RegistrationStatus.WAITLISTED))
                .thenReturn(Optional.of(next));

        service.cancel(10L, 2L);

        assertThat(mine.getStatus()).isEqualTo(RegistrationStatus.CANCELLED);
        assertThat(mine.getQrToken()).isNull();
        assertThat(next.getStatus()).isEqualTo(RegistrationStatus.REGISTERED);
        assertThat(next.getQrToken()).isNotNull();
        verify(notificationService).notify(eq(waiting), eq(event), eq(NotificationType.WAITLIST_PROMOTED),
                anyString(), anyString(), eq(true));
    }

    @Test
    void leavingTheWaitlistDoesNotPromoteAnyone() {
        Registration mine = registration(5, event, student, RegistrationStatus.WAITLISTED, NOW.minusDays(1));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdAndUserId(10L, 2L)).thenReturn(Optional.of(mine));

        service.cancel(10L, 2L);

        assertThat(mine.getStatus()).isEqualTo(RegistrationStatus.CANCELLED);
        verify(registrationRepository, never()).findFirstByEventIdAndStatusOrderByRegisteredAtAscIdAsc(any(), any());
    }

    @Test
    void checkInIsRefusedBeforeTheWindowOpens() {
        Registration ticket = registration(5, event, student, RegistrationStatus.REGISTERED, NOW);
        when(registrationRepository.findByQrToken("abc")).thenReturn(Optional.of(ticket));
        when(userRepository.findById(1L)).thenReturn(Optional.of(organiser));

        assertThatThrownBy(() -> service.checkInByToken("abc", 1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Check-in is open");
        assertThat(ticket.getStatus()).isEqualTo(RegistrationStatus.REGISTERED);
    }

    @Test
    void checkInMarksAttendanceDuringTheEvent() {
        LocalDateTime duringEvent = event.getStartTime().plusMinutes(15);
        RegistrationService serviceDuringEvent = serviceAt(duringEvent);
        Registration ticket = registration(5, event, student, RegistrationStatus.REGISTERED, NOW);
        when(registrationRepository.findByQrToken("abc")).thenReturn(Optional.of(ticket));
        when(userRepository.findById(1L)).thenReturn(Optional.of(organiser));

        serviceDuringEvent.checkInByToken("abc", 1L);

        assertThat(ticket.getStatus()).isEqualTo(RegistrationStatus.ATTENDED);
        assertThat(ticket.getCheckedInAt()).isEqualTo(duringEvent);
        assertThatThrownBy(() -> serviceDuringEvent.checkInByToken("abc", 1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already checked in");
    }
}
