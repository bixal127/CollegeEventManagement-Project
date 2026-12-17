package com.campusevents.service;

import com.campusevents.domain.*;
import com.campusevents.exception.BusinessException;
import com.campusevents.exception.ForbiddenException;
import com.campusevents.exception.NotFoundException;
import com.campusevents.repository.EventRepository;
import com.campusevents.repository.RegistrationRepository;
import com.campusevents.repository.UserRepository;
import com.campusevents.util.Formats;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Seats, waitlist and check-in.
 * Every operation that changes who holds a seat locks the event row first, so two people can
 * never take the last seat at the same time.
 */
@Service
public class RegistrationService {

    private final RegistrationRepository registrationRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    public RegistrationService(RegistrationRepository registrationRepository, EventRepository eventRepository,
                               UserRepository userRepository, NotificationService notificationService, Clock clock) {
        this.registrationRepository = registrationRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ register / cancel

    @Transactional
    public Registration register(Long eventId, Long userId) {
        Event event = lockEvent(eventId);
        LocalDateTime now = now();
        if (!event.isPublished()) {
            throw new BusinessException("This event is not open for registration");
        }
        if (!event.isRegistrationOpen(now)) {
            throw new BusinessException("Registration for this event has closed");
        }
        User user = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));

        Registration registration = registrationRepository.findByEventIdAndUserId(eventId, userId).orElse(null);
        if (registration != null && registration.getStatus() != RegistrationStatus.CANCELLED) {
            throw new BusinessException(registration.getStatus() == RegistrationStatus.WAITLISTED
                    ? "You are already on the waitlist for this event"
                    : "You are already registered for this event");
        }
        if (registration == null) {
            registration = new Registration(event, user);
        }
        registration.setRegisteredAt(now);

        long seatsTaken = registrationRepository.countByEventIdAndStatusIn(eventId, RegistrationStatus.SEAT_HOLDING);
        if (seatsTaken < event.getCapacity()) {
            registration.confirmSeat();
            registrationRepository.save(registration);
            notificationService.notify(user, event, NotificationType.REGISTRATION_CONFIRMED,
                    "You're registered: " + event.getTitle(),
                    "Your seat for \"" + event.getTitle() + "\" on " + Formats.dateTime(event.getStartTime())
                            + " at " + event.getVenue().getName()
                            + " is confirmed. Show the QR ticket from My Registrations at the entrance.", true);
        } else {
            registration.waitlist();
            registrationRepository.save(registration);
            long position = waitlistPosition(registration);
            notificationService.notify(user, event, NotificationType.WAITLISTED,
                    "You're on the waitlist: " + event.getTitle(),
                    "\"" + event.getTitle() + "\" is full. You are #" + position
                            + " on the waitlist and will get a seat automatically if one frees up.", true);
        }
        return registration;
    }

    @Transactional
    public void cancel(Long eventId, Long userId) {
        Event event = lockEvent(eventId);
        Registration registration = registrationRepository.findByEventIdAndUserId(eventId, userId)
                .orElseThrow(() -> new BusinessException("You are not registered for this event"));
        if (registration.getStatus() == RegistrationStatus.ATTENDED) {
            throw new BusinessException("You have already attended this event");
        }
        if (registration.getStatus() == RegistrationStatus.CANCELLED) {
            throw new BusinessException("Your registration is already cancelled");
        }
        if (event.hasStarted(now())) {
            throw new BusinessException("You can't cancel after the event has started");
        }
        boolean heldSeat = registration.getStatus() == RegistrationStatus.REGISTERED;
        registration.cancel();

        if (heldSeat && event.isPublished()) {
            promoteWaitlisted(event);
        }
    }

    /**
     * Fills free seats from the front of the waitlist. The caller must already hold the event lock.
     *
     * @return number of people promoted
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int promoteWaitlisted(Event event) {
        long seatsTaken = registrationRepository.countByEventIdAndStatusIn(event.getId(), RegistrationStatus.SEAT_HOLDING);
        int promoted = 0;
        while (seatsTaken < event.getCapacity()) {
            Optional<Registration> next = registrationRepository
                    .findFirstByEventIdAndStatusOrderByRegisteredAtAscIdAsc(event.getId(), RegistrationStatus.WAITLISTED);
            if (next.isEmpty()) {
                break;
            }
            Registration registration = next.get();
            registration.confirmSeat();
            registrationRepository.flush();
            seatsTaken++;
            promoted++;
            notificationService.notify(registration.getUser(), event, NotificationType.WAITLIST_PROMOTED,
                    "A seat opened up: " + event.getTitle(),
                    "Good news! A seat became available and you are now registered for \"" + event.getTitle()
                            + "\" on " + Formats.dateTime(event.getStartTime())
                            + ". Your QR ticket is in My Registrations.", true);
        }
        return promoted;
    }

    // ------------------------------------------------------------------ check-in

    /** Looks up a ticket for the check-in confirmation page without changing it. */
    @Transactional(readOnly = true)
    public Registration findTicket(String token, Long actorId) {
        Registration registration = registrationRepository.findByQrToken(token)
                .orElseThrow(() -> new NotFoundException("This ticket is not valid. It may have been cancelled."));
        requireCanManage(registration.getEvent(), actorId);
        return registration;
    }

    @Transactional
    public Registration checkInByToken(String token, Long actorId) {
        Registration registration = registrationRepository.findByQrToken(token)
                .orElseThrow(() -> new NotFoundException("This ticket is not valid. It may have been cancelled."));
        return checkIn(registration, actorId);
    }

    @Transactional
    public Registration checkInById(Long registrationId, Long actorId) {
        Registration registration = registrationRepository.findDetailedById(registrationId)
                .orElseThrow(() -> new NotFoundException("Registration not found"));
        return checkIn(registration, actorId);
    }

    private Registration checkIn(Registration registration, Long actorId) {
        Event event = registration.getEvent();
        requireCanManage(event, actorId);
        if (registration.getStatus() == RegistrationStatus.ATTENDED) {
            throw new BusinessException(registration.getUser().getFullName() + " was already checked in at "
                    + Formats.time(registration.getCheckedInAt()));
        }
        if (registration.getStatus() != RegistrationStatus.REGISTERED) {
            throw new BusinessException("This ticket is not valid (" + registration.getStatus().getLabel() + ")");
        }
        LocalDateTime now = now();
        if (!event.isCheckInOpen(now)) {
            throw new BusinessException("Check-in is open from " + Event.CHECK_IN_OPENS_MINUTES_BEFORE / 60
                    + " hours before the event starts until it ends");
        }
        registration.markAttended(now);
        return registration;
    }

    // ------------------------------------------------------------------ queries

    @Transactional(readOnly = true)
    public Optional<Registration> findForUser(Long eventId, Long userId) {
        return registrationRepository.findByEventIdAndUserId(eventId, userId);
    }

    @Transactional(readOnly = true)
    public List<Registration> forUser(Long userId) {
        return registrationRepository.findAllForUser(userId);
    }

    @Transactional(readOnly = true)
    public List<Registration> upcomingForUser(Long userId) {
        return registrationRepository.findUpcomingForUser(userId,
                EnumSet.of(RegistrationStatus.REGISTERED, RegistrationStatus.WAITLISTED), now());
    }

    @Transactional(readOnly = true)
    public List<Registration> participants(Long eventId, Long actorId) {
        Event event = eventRepository.findDetailedById(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found"));
        requireCanManage(event, actorId);
        return registrationRepository.findAllByEventIdAndStatusInOrderByStatusAscRegisteredAtAsc(
                eventId, RegistrationStatus.ACTIVE);
    }

    /** The user's own confirmed ticket, used to render their QR code. */
    @Transactional(readOnly = true)
    public Registration ownTicket(Long registrationId, Long userId) {
        Registration registration = registrationRepository.findDetailedById(registrationId)
                .filter(r -> r.getUser().getId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Ticket not found"));
        if (registration.getQrToken() == null) {
            throw new NotFoundException("This registration has no active ticket");
        }
        return registration;
    }

    @Transactional(readOnly = true)
    public long seatsTaken(Long eventId) {
        return registrationRepository.countByEventIdAndStatusIn(eventId, RegistrationStatus.SEAT_HOLDING);
    }

    @Transactional(readOnly = true)
    public long waitlistSize(Long eventId) {
        return registrationRepository.countByEventIdAndStatus(eventId, RegistrationStatus.WAITLISTED);
    }

    /** Seats taken for each of the given events (events with no registrations are absent). */
    @Transactional(readOnly = true)
    public Map<Long, Long> seatsTakenByEvent(Collection<Long> eventIds) {
        if (eventIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> result = new HashMap<>();
        for (Object[] row : registrationRepository.countByEventIds(eventIds, RegistrationStatus.SEAT_HOLDING)) {
            result.put((Long) row[0], (Long) row[1]);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public long waitlistPosition(Registration registration) {
        if (registration.getStatus() != RegistrationStatus.WAITLISTED) {
            return 0;
        }
        return registrationRepository.countWaitlistedAhead(registration.getEvent().getId(),
                registration.getRegisteredAt(), registration.getId()) + 1;
    }

    // ------------------------------------------------------------------ helpers

    private void requireCanManage(Event event, Long actorId) {
        User actor = userRepository.findById(actorId).orElseThrow(() -> new NotFoundException("User not found"));
        boolean allowed = actor.getRole() == Role.ADMIN
                || (actor.getRole() == Role.FACULTY && event.getCreatedBy().getId().equals(actorId));
        if (!allowed) {
            throw new ForbiddenException("Only the event's organiser or an administrator can do this");
        }
    }

    private Event lockEvent(Long eventId) {
        return eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found"));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
