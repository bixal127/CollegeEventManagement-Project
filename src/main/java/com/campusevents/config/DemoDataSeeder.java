package com.campusevents.config;

import com.campusevents.domain.*;
import com.campusevents.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Fills an empty database with demo users, venues, events, registrations and feedback,
 * so every feature can be tried straight away. Disable with SEED_DEMO_DATA=false.
 */
@Component
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository users;
    private final VenueRepository venues;
    private final EventRepository events;
    private final RegistrationRepository registrations;
    private final FeedbackRepository feedback;
    private final NotificationRepository notifications;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public DemoDataSeeder(UserRepository users, VenueRepository venues, EventRepository events,
                          RegistrationRepository registrations, FeedbackRepository feedback,
                          NotificationRepository notifications, PasswordEncoder passwordEncoder, Clock clock) {
        this.users = users;
        this.venues = venues;
        this.events = events;
        this.registrations = registrations;
        this.feedback = feedback;
        this.notifications = notifications;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        log.info("Empty database: inserting demo data");
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.HOURS);

        // ---------- users ----------
        User admin = user("Campus Admin", "admin@campus.edu", "Admin@123", Role.ADMIN, "Administration");
        User faculty = user("Dr. Maya Collins", "faculty@campus.edu", "Faculty@123", Role.FACULTY, "Computer Science");
        User faculty2 = user("Prof. Daniel Okafor", "daniel@campus.edu", "Faculty@123", Role.FACULTY, "Fine Arts");
        User student = user("Alex Rivera", "student@campus.edu", "Student@123", Role.STUDENT, "Computer Science");
        List<User> students = new ArrayList<>(List.of(student,
                user("Priya Nair", "priya@campus.edu", "Student@123", Role.STUDENT, "Computer Science"),
                user("Sam Wilson", "sam@campus.edu", "Student@123", Role.STUDENT, "Business"),
                user("Lena Fischer", "lena@campus.edu", "Student@123", Role.STUDENT, "Fine Arts"),
                user("Omar Haddad", "omar@campus.edu", "Student@123", Role.STUDENT, "Engineering"),
                user("Mei Chen", "mei@campus.edu", "Student@123", Role.STUDENT, "Computer Science"),
                user("Jonas Berg", "jonas@campus.edu", "Student@123", Role.STUDENT, "Engineering"),
                user("Grace Kim", "grace@campus.edu", "Student@123", Role.STUDENT, "Business")));

        // ---------- venues ----------
        Venue auditorium = venues.save(new Venue("Main Auditorium", "Block A, Ground Floor", 300));
        Venue seminarHall = venues.save(new Venue("Seminar Hall A", "Block B, 1st Floor", 80));
        Venue lab = venues.save(new Venue("Computer Lab 2", "Block C, 2nd Floor", 40));
        Venue ground = venues.save(new Venue("Sports Ground", "Behind the library", 500));
        venues.save(new Venue("Conference Room", "Admin Block, 3rd Floor", 25));

        // ---------- upcoming events ----------
        Event workshop = event("Spring Boot Hands-on Workshop",
                "Build a REST API from scratch with Spring Boot, JPA and MySQL. Bring your laptop with JDK 21+ installed. "
                        + "Only a few seats, so the waitlist is in action!",
                EventCategory.WORKSHOP, lab, now.plusDays(3).withHour(10), 3, 4, faculty, EventStatus.PUBLISHED);
        register(workshop, students.get(1), now.minusDays(2));
        register(workshop, students.get(2), now.minusDays(2).plusHours(1));
        register(workshop, students.get(3), now.minusDays(1));
        waitlist(workshop, students.get(4), now.minusHours(20));

        Event seminar = event("AI & Careers Seminar",
                "Industry speakers discuss how AI is changing software careers, followed by a Q&A session. "
                        + "Happening today: organisers can try QR check-in on this event.",
                EventCategory.SEMINAR, seminarHall, now.plusHours(1), 60, 2, faculty, EventStatus.PUBLISHED);
        register(seminar, student, now.minusDays(3));
        register(seminar, students.get(5), now.minusDays(2));
        register(seminar, students.get(6), now.minusDays(1));

        Event fest = event("Annual Cultural Fest",
                "Music, dance, drama and food stalls from every department. The biggest evening of the year.",
                EventCategory.CULTURAL, auditorium, now.plusDays(10).withHour(16), 250, 5, admin, EventStatus.PUBLISHED);
        for (int i = 0; i < students.size(); i++) {
            register(fest, students.get(i), now.minusDays(1).plusMinutes(i));
        }

        Event football = event("Inter-College Football Cup",
                "Knock-out tournament with eight college teams. Come and support your team!",
                EventCategory.SPORTS, ground, now.plusDays(18).withHour(9), 400, 8, admin, EventStatus.PUBLISHED);
        register(football, students.get(4), now.minusHours(5));
        register(football, students.get(6), now.minusHours(4));

        event("Robotics Club Demo Day",
                "Student teams demonstrate line-following robots and a robotic arm built this semester.",
                EventCategory.CLUB, seminarHall, now.plusDays(14).withHour(13), 70, 3, faculty, EventStatus.PENDING_APPROVAL);

        Event art = event("Watercolour Basics",
                "An introductory watercolour session. Materials provided.",
                EventCategory.WORKSHOP, lab, now.plusDays(6).withHour(14), 20, 2, faculty2, EventStatus.PUBLISHED);
        register(art, students.get(3), now.minusHours(2));

        // ---------- past events (for feedback and the dashboard) ----------
        Event hackathon = event("Campus Hackathon",
                "24-hour hackathon on sustainability. Teams of up to four.",
                EventCategory.TECHNICAL, auditorium, now.minusDays(20).withHour(9), 100, 24, faculty, EventStatus.PUBLISHED);
        String[] comments = {"Brilliant organisation and great mentors!", "Loved it, but the Wi-Fi was slow.",
                "Would join again next year.", "Too long for me, still fun.", "Best event this semester."};
        int[] ratings = {5, 4, 5, 3, 5};
        for (int i = 0; i < 6; i++) {
            Registration r = register(hackathon, students.get(i), now.minusDays(30));
            if (i < 5) {
                r.markAttended(hackathon.getStartTime().plusMinutes(10L * i));
                feedback.save(new Feedback(hackathon, students.get(i), ratings[i], comments[i]));
            }
        }

        Event photo = event("Photography Walk",
                "A guided photography walk around the old town, followed by a short editing session.",
                EventCategory.CLUB, ground, now.minusDays(45).withHour(7), 30, 3, faculty2, EventStatus.PUBLISHED);
        for (int i = 2; i < 7; i++) {
            Registration r = register(photo, students.get(i), now.minusDays(50));
            if (i != 4) {
                r.markAttended(photo.getStartTime().plusMinutes(5));
            }
        }
        feedback.save(new Feedback(photo, students.get(2), 4, "Great views, early start though!"));
        feedback.save(new Feedback(photo, students.get(3), 4, null));

        Event cancelled = event("Guest Lecture: Cloud Computing",
                "Cancelled because the speaker could not travel.",
                EventCategory.SEMINAR, seminarHall, now.plusDays(4).withHour(11), 60, 2, faculty, EventStatus.CANCELLED);

        // ---------- a few notifications so the bell is not empty ----------
        notifications.save(new Notification(student, seminar, NotificationType.REGISTRATION_CONFIRMED,
                "You're registered: " + seminar.getTitle(),
                "Your seat is confirmed. Show the QR ticket from My Registrations at the entrance."));
        notifications.save(new Notification(student, fest, NotificationType.EVENT_PUBLISHED,
                "New event: " + fest.getTitle(), "Registration is open."));
        notifications.save(new Notification(student, cancelled, NotificationType.EVENT_CANCELLED,
                "Event cancelled: " + cancelled.getTitle(), "Sorry, this event has been cancelled."));

        log.info("Demo data ready. Sign in as admin@campus.edu / Admin@123, faculty@campus.edu / Faculty@123 "
                + "or student@campus.edu / Student@123");
    }

    private User user(String name, String email, String password, Role role, String department) {
        User user = new User(name, email, passwordEncoder.encode(password), role);
        user.setDepartment(department);
        return users.save(user);
    }

    private Event event(String title, String description, EventCategory category, Venue venue,
                        LocalDateTime start, int capacity, int hours, User creator, EventStatus status) {
        Event event = new Event();
        event.setTitle(title);
        event.setDescription(description);
        event.setCategory(category);
        event.setVenue(venue);
        event.setStartTime(start);
        event.setEndTime(start.plusHours(hours));
        event.setRegistrationDeadline(start);
        event.setCapacity(capacity);
        event.setStatus(status);
        event.setCreatedBy(creator);
        return events.save(event);
    }

    private Registration register(Event event, User user, LocalDateTime when) {
        Registration registration = new Registration(event, user);
        registration.setRegisteredAt(when);
        registration.confirmSeat();
        return registrations.save(registration);
    }

    private void waitlist(Event event, User user, LocalDateTime when) {
        Registration registration = new Registration(event, user);
        registration.setRegisteredAt(when);
        registration.waitlist();
        registrations.save(registration);
    }
}
