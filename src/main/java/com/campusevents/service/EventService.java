package com.campusevents.service;

import com.campusevents.domain.*;
import com.campusevents.dto.EventForm;
import com.campusevents.exception.BusinessException;
import com.campusevents.exception.ForbiddenException;
import com.campusevents.exception.NotFoundException;
import com.campusevents.repository.EventRepository;
import com.campusevents.repository.RegistrationRepository;
import com.campusevents.repository.UserRepository;
import com.campusevents.repository.VenueRepository;
import com.campusevents.util.Formats;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Event lifecycle: create → (approval) → published → edited / cancelled.
 * Faculty submissions need admin approval; admin-created events are published immediately.
 */
@Service
public class EventService {

    static final Duration MAX_EVENT_LENGTH = Duration.ofDays(7);
    private static final int PAGE_SIZE = 9;

    private final EventRepository eventRepository;
    private final VenueRepository venueRepository;
    private final UserRepository userRepository;
    private final RegistrationRepository registrationRepository;
    private final RegistrationService registrationService;
    private final NotificationService notificationService;
    private final Clock clock;

    public EventService(EventRepository eventRepository, VenueRepository venueRepository,
                        UserRepository userRepository, RegistrationRepository registrationRepository,
                        RegistrationService registrationService, NotificationService notificationService,
                        Clock clock) {
        this.eventRepository = eventRepository;
        this.venueRepository = venueRepository;
        this.userRepository = userRepository;
        this.registrationRepository = registrationRepository;
        this.registrationService = registrationService;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ queries

    @Transactional(readOnly = true)
    public Event getForViewing(Long eventId, Long viewerId) {
        Event event = eventRepository.findDetailedById(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found"));
        boolean publiclyVisible = event.getStatus() == EventStatus.PUBLISHED
                || event.getStatus() == EventStatus.CANCELLED;
        if (!publiclyVisible && !canManage(event, loadUser(viewerId))) {
            throw new NotFoundException("Event not found");
        }
        return event;
    }

    @Transactional(readOnly = true)
    public Event getForManaging(Long eventId, Long actorId) {
        Event event = eventRepository.findDetailedById(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found"));
        requireCanManage(event, loadUser(actorId));
        return event;
    }

    @Transactional(readOnly = true)
    public Page<Event> search(String query, EventCategory category, boolean past, int page) {
        String q = StringUtils.hasText(query) ? query.trim() : null;
        LocalDateTime now = now();
        if (past) {
            return eventRepository.searchPast(q, category, now,
                    PageRequest.of(page, PAGE_SIZE, Sort.by("startTime").descending()));
        }
        return eventRepository.searchUpcoming(q, category, now,
                PageRequest.of(page, PAGE_SIZE, Sort.by("startTime").ascending()));
    }

    @Transactional(readOnly = true)
    public List<Event> upcoming() {
        return eventRepository.findTop5ByStatusAndEndTimeAfterOrderByStartTimeAsc(EventStatus.PUBLISHED, now());
    }

    @Transactional(readOnly = true)
    public List<Event> pendingApproval() {
        return eventRepository.findAllByStatusOrderByStartTimeAsc(EventStatus.PENDING_APPROVAL);
    }

    @Transactional(readOnly = true)
    public List<Event> createdBy(Long userId) {
        return eventRepository.findAllByCreatedByIdOrderByStartTimeDesc(userId);
    }

    @Transactional(readOnly = true)
    public List<Event> publishedBetween(LocalDateTime from, LocalDateTime to) {
        return eventRepository.findAllByStatusAndStartTimeBeforeAndEndTimeAfterOrderByStartTimeAsc(
                EventStatus.PUBLISHED, to, from);
    }

    @Transactional(readOnly = true)
    public long pendingCount() {
        return eventRepository.countByStatus(EventStatus.PENDING_APPROVAL);
    }

    public boolean canManage(Event event, User user) {
        return user.getRole() == Role.ADMIN
                || (user.getRole() == Role.FACULTY && event.getCreatedBy().getId().equals(user.getId()));
    }

    // ------------------------------------------------------------------ commands

    @Transactional
    public Event create(EventForm form, Long creatorId) {
        User creator = loadUser(creatorId);
        if (!creator.getRole().canOrganize()) {
            throw new ForbiddenException("Only faculty and administrators can create events");
        }
        Venue venue = loadActiveVenue(form.getVenueId());
        LocalDateTime deadline = validateSchedule(form, venue, null);

        Event event = new Event();
        apply(event, form, venue, deadline);
        event.setCreatedBy(creator);
        event.setStatus(creator.getRole() == Role.ADMIN ? EventStatus.PUBLISHED : EventStatus.PENDING_APPROVAL);
        eventRepository.save(event);

        if (event.isPublished()) {
            announce(event);
        } else {
            notifyAdminsOfSubmission(event, "New event awaiting approval");
        }
        return event;
    }

    @Transactional
    public Event update(Long eventId, EventForm form, Long actorId) {
        User actor = loadUser(actorId);
        Event event = lockEvent(eventId);
        requireCanManage(event, actor);
        LocalDateTime now = now();
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new BusinessException("Cancelled events can't be edited");
        }
        if (event.hasStarted(now)) {
            throw new BusinessException("Events that have already started can't be edited");
        }

        Venue venue = Objects.equals(event.getVenue().getId(), form.getVenueId())
                ? event.getVenue()
                : loadActiveVenue(form.getVenueId());
        LocalDateTime deadline = validateSchedule(form, venue, event);

        long seatsTaken = registrationRepository.countByEventIdAndStatusIn(eventId, RegistrationStatus.SEAT_HOLDING);
        if (form.getCapacity() < seatsTaken) {
            throw new BusinessException("Capacity can't be lower than the " + seatsTaken
                    + " people already registered");
        }

        Venue oldVenue = event.getVenue();
        LocalDateTime oldStart = event.getStartTime();
        LocalDateTime oldEnd = event.getEndTime();
        int oldCapacity = event.getCapacity();

        apply(event, form, venue, deadline);

        boolean venueChanged = !oldVenue.getId().equals(venue.getId());
        boolean timeChanged = !oldStart.equals(event.getStartTime()) || !oldEnd.equals(event.getEndTime());
        if (timeChanged) {
            event.setReminderSent(false); // the 24-hour reminder must go out again for the new time
        }

        if (event.getStatus() == EventStatus.REJECTED) {
            event.setStatus(EventStatus.PENDING_APPROVAL);
            event.setRejectionReason(null);
            notifyAdminsOfSubmission(event, "Event resubmitted for approval");
        }

        if (event.isPublished()) {
            if (venueChanged || timeChanged) {
                notifyChange(event, oldVenue, venueChanged, timeChanged);
            }
            if (event.getCapacity() > oldCapacity) {
                registrationService.promoteWaitlisted(event);
            }
        }
        return event;
    }

    @Transactional
    public void approve(Long eventId, Long adminId) {
        User admin = loadUser(adminId);
        requireAdmin(admin);
        Event event = lockEvent(eventId);
        if (event.getStatus() != EventStatus.PENDING_APPROVAL) {
            throw new BusinessException("Only events awaiting approval can be approved");
        }
        if (event.hasStarted(now())) {
            throw new BusinessException("This event's start time has already passed; ask the organiser to reschedule it");
        }
        requireNoClash(event.getVenue(), event.getStartTime(), event.getEndTime(), event.getId());
        event.setStatus(EventStatus.PUBLISHED);
        event.setRejectionReason(null);

        notificationService.notify(event.getCreatedBy(), event, NotificationType.EVENT_APPROVED,
                "Event approved: " + event.getTitle(),
                "Your event \"" + event.getTitle() + "\" was approved and is now open for registration.", true);
        announce(event);
    }

    @Transactional
    public void reject(Long eventId, Long adminId, String reason) {
        User admin = loadUser(adminId);
        requireAdmin(admin);
        if (!StringUtils.hasText(reason)) {
            throw new BusinessException("Please give a reason for rejecting the event");
        }
        Event event = lockEvent(eventId);
        if (event.getStatus() != EventStatus.PENDING_APPROVAL) {
            throw new BusinessException("Only events awaiting approval can be rejected");
        }
        event.setStatus(EventStatus.REJECTED);
        event.setRejectionReason(reason.trim());

        notificationService.notify(event.getCreatedBy(), event, NotificationType.EVENT_REJECTED,
                "Event not approved: " + event.getTitle(),
                "Your event \"" + event.getTitle() + "\" was not approved. Reason: " + reason.trim()
                        + "\nYou can edit the event and it will be resubmitted for approval.", true);
    }

    @Transactional
    public void cancel(Long eventId, Long actorId, String reason) {
        User actor = loadUser(actorId);
        Event event = lockEvent(eventId);
        requireCanManage(event, actor);
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new BusinessException("This event is already cancelled");
        }
        if (event.hasEnded(now())) {
            throw new BusinessException("Finished events can't be cancelled");
        }
        boolean wasPublished = event.isPublished();
        event.setStatus(EventStatus.CANCELLED);

        if (wasPublished) {
            String why = StringUtils.hasText(reason) ? "\nReason: " + reason.trim() : "";
            notificationService.notifyAll(activeAttendees(event), event, NotificationType.EVENT_CANCELLED,
                    "Event cancelled: " + event.getTitle(),
                    "Sorry, \"" + event.getTitle() + "\" scheduled for "
                            + Formats.dateTime(event.getStartTime()) + " has been cancelled." + why, true);
        }
    }

    // ------------------------------------------------------------------ rules

    /**
     * Checks times, capacity and venue availability. Returns the effective registration deadline.
     *
     * @param existing the event being edited, or {@code null} when creating
     */
    LocalDateTime validateSchedule(EventForm form, Venue venue, Event existing) {
        LocalDateTime start = form.getStartTime();
        LocalDateTime end = form.getEndTime();
        if (!end.isAfter(start)) {
            throw new BusinessException("End time must be after the start time");
        }
        if (Duration.between(start, end).compareTo(MAX_EVENT_LENGTH) > 0) {
            throw new BusinessException("An event can last at most 7 days");
        }
        boolean startChanged = existing == null || !start.equals(existing.getStartTime());
        if (startChanged && !start.isAfter(now())) {
            throw new BusinessException("Start time must be in the future");
        }
        LocalDateTime deadline = form.getRegistrationDeadline() != null ? form.getRegistrationDeadline() : start;
        if (deadline.isAfter(start)) {
            throw new BusinessException("Registration must close before the event starts");
        }
        if (form.getCapacity() > venue.getCapacity()) {
            throw new BusinessException("Capacity (" + form.getCapacity() + ") is more than "
                    + venue.getName() + " can hold (" + venue.getCapacity() + ")");
        }
        requireNoClash(venue, start, end, existing == null ? null : existing.getId());
        return deadline;
    }

    private void requireNoClash(Venue venue, LocalDateTime start, LocalDateTime end, Long excludeId) {
        List<Event> clashes = eventRepository.findClashes(venue.getId(), start, end, excludeId,
                EventStatus.BOOKING_STATUSES);
        if (!clashes.isEmpty()) {
            Event clash = clashes.getFirst();
            throw new BusinessException(venue.getName() + " is already booked for \"" + clash.getTitle()
                    + "\" (" + Formats.range(clash.getStartTime(), clash.getEndTime())
                    + "). Choose another venue or time.");
        }
    }

    private void apply(Event event, EventForm form, Venue venue, LocalDateTime deadline) {
        event.setTitle(form.getTitle().trim());
        event.setDescription(form.getDescription().trim());
        event.setCategory(form.getCategory());
        event.setVenue(venue);
        event.setStartTime(form.getStartTime());
        event.setEndTime(form.getEndTime());
        event.setRegistrationDeadline(deadline);
        event.setCapacity(form.getCapacity());
    }

    // ------------------------------------------------------------------ notifications

    private void announce(Event event) {
        List<User> audience = userRepository.findAllByEnabledTrue().stream()
                .filter(u -> !u.getId().equals(event.getCreatedBy().getId()))
                .toList();
        notificationService.notifyAll(audience, event, NotificationType.EVENT_PUBLISHED,
                "New event: " + event.getTitle(),
                event.getCategory().getLabel() + " · " + Formats.dateTime(event.getStartTime())
                        + " · " + event.getVenue().getName() + ". Registration is open.", false);
    }

    private void notifyAdminsOfSubmission(Event event, String title) {
        List<User> admins = userRepository.findAllByRoleAndEnabledTrue(Role.ADMIN);
        notificationService.notifyAll(admins, event, NotificationType.EVENT_SUBMITTED, title,
                event.getCreatedBy().getFullName() + " submitted \"" + event.getTitle() + "\" for "
                        + Formats.dateTime(event.getStartTime()) + ".", false);
    }

    private void notifyChange(Event event, Venue oldVenue, boolean venueChanged, boolean timeChanged) {
        List<String> changes = new ArrayList<>();
        if (venueChanged) {
            changes.add("Venue changed from " + oldVenue.getName() + " to " + event.getVenue().getName() + ".");
        }
        if (timeChanged) {
            changes.add("New time: " + Formats.range(event.getStartTime(), event.getEndTime()) + ".");
        }
        notificationService.notifyAll(activeAttendees(event), event, NotificationType.EVENT_UPDATED,
                "Event updated: " + event.getTitle(),
                "\"" + event.getTitle() + "\" has changed. " + String.join(" ", changes), true);
    }

    private List<User> activeAttendees(Event event) {
        return registrationRepository
                .findAllByEventIdAndStatusInOrderByStatusAscRegisteredAtAsc(event.getId(), RegistrationStatus.ACTIVE)
                .stream().map(Registration::getUser).toList();
    }

    // ------------------------------------------------------------------ helpers

    private Event lockEvent(Long eventId) {
        return eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new NotFoundException("Event not found"));
    }

    private Venue loadActiveVenue(Long venueId) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new BusinessException("Venue not found"));
        if (!venue.isActive()) {
            throw new BusinessException(venue.getName() + " is not available for booking");
        }
        return venue;
    }

    private User loadUser(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
    }

    private void requireCanManage(Event event, User user) {
        if (!canManage(event, user)) {
            throw new ForbiddenException("You can only manage events you created");
        }
    }

    private void requireAdmin(User user) {
        if (user.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only administrators can do this");
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
