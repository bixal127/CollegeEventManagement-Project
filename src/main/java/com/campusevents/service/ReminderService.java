package com.campusevents.service;

import com.campusevents.domain.*;
import com.campusevents.repository.EventRepository;
import com.campusevents.repository.RegistrationRepository;
import com.campusevents.util.Formats;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

/** Reminds registered attendees about events starting within the next 24 hours (once per event). */
@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    public ReminderService(EventRepository eventRepository, RegistrationRepository registrationRepository,
                           NotificationService notificationService, Clock clock) {
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    @Transactional
    public int sendDueReminders() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Event> due = eventRepository.findAllByStatusAndReminderSentFalseAndStartTimeBetween(
                EventStatus.PUBLISHED, now, now.plusHours(24));
        for (Event event : due) {
            List<User> attendees = registrationRepository
                    .findAllByEventIdAndStatusInOrderByStatusAscRegisteredAtAsc(event.getId(),
                            EnumSet.of(RegistrationStatus.REGISTERED))
                    .stream().map(Registration::getUser).toList();
            notificationService.notifyAll(attendees, event, NotificationType.REMINDER,
                    "Reminder: " + event.getTitle() + " is coming up",
                    "\"" + event.getTitle() + "\" starts " + Formats.dateTime(event.getStartTime())
                            + " at " + event.getVenue().getName()
                            + ". Don't forget your QR ticket from My Registrations.", true);
            event.setReminderSent(true);
            log.info("Sent reminder for event {} to {} attendee(s)", event.getId(), attendees.size());
        }
        return due.size();
    }
}
