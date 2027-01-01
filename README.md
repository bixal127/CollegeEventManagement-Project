# CampusEvents: College Event Management & Notification System

A web platform where colleges publish events, students register for them, and everyone is
kept informed automatically, from approval to the 24-hour reminder to QR check-in at the door.

Built with **Java 25 · Spring Boot 4 · Spring Security · Spring Data JPA (Hibernate 7) · MySQL · Flyway · Thymeleaf · Bootstrap 5**.

## Features

| Area | What it does |
|---|---|
| **Roles** | Admin, Faculty and Student, with role-based access via Spring Security (BCrypt passwords, CSRF protection). |
| **Approval workflow** | Faculty submit events → admins approve or reject with a reason → the organiser is notified. Rejected events can be edited and resubmitted. Admin-created events publish instantly. |
| **Venue clash detection** | An event can't be booked into a venue that already has an overlapping pending or published event. Capacity can't exceed the venue's size. |
| **Seat limit + automatic waitlist** | When an event is full, new sign-ups join a waitlist. When someone cancels (or the organiser raises capacity), the next person is promoted automatically and emailed. Registration uses a `SELECT … FOR UPDATE` row lock so seats are never oversold under concurrent requests. |
| **QR check-in** | Every confirmed registration gets a unique QR ticket. Organisers scan it in the browser (camera) or with a phone, confirm, and attendance is recorded. Check-in opens 2 hours before the event. |
| **Notifications** | In-app notification centre (with unread badge) plus email. Emails are sent only **after the transaction commits**, asynchronously, so a failed or rolled-back action never emails anyone. |
| **Automatic reminders** | A scheduled job emails registered attendees once, 24 hours before the event. Rescheduling an event re-arms the reminder. |
| **Change & cancellation alerts** | Moving an event's venue or time, or cancelling it, notifies everyone registered or waitlisted. |
| **Feedback** | Only attendees who were checked in can rate an event (1–5 ★) and comment, once. |
| **Admin dashboard & reports** | KPIs (users, events, seats, attendance rate, average rating), charts for seats by category and events per month, most popular and top-rated events, and CSV exports (all events; participants per event). |
| **Calendar** | Month/week/list calendar of all published events, plus "Add to Google Calendar". |
| **Search** | Search upcoming and past events by keyword and category, with pagination. |

## Architecture

```
src/main/java/com/campusevents
├── config/        Security, clock/async/scheduling, demo data seeder
├── domain/        JPA entities + enums (User, Venue, Event, Registration, Feedback, Notification)
├── repository/    Spring Data repositories (JPQL queries, entity graphs, pessimistic lock)
├── service/       Business rules: EventService, RegistrationService, NotificationService, ...
├── scheduler/     24-hour reminder job
├── security/      UserDetails adapter
├── dto/           Validated form objects and dashboard DTOs
├── exception/     Business/NotFound/Forbidden exceptions + global handler
└── web/           Controllers (MVC + one JSON endpoint for the calendar)
src/main/resources
├── db/migration/  Flyway SQL migrations (the schema lives here, not in Hibernate)
└── templates/     Thymeleaf views
```

### Database

```
users ─┬─< events >── venues
       ├─< registrations >─┐   (event_id, user_id unique; status REGISTERED / WAITLISTED / ATTENDED / CANCELLED; qr_token)
       ├─< feedback >──────┤   (one per user per event, rating 1–5)
       └─< notifications >─┘
```

## Running locally

**Requirements:** JDK 25, and MySQL 8 **or** MariaDB (e.g. XAMPP). Maven isn't needed; the wrapper is included.

1. Start your database server (XAMPP: start **MySQL** in the control panel).
2. Run:
   ```bash
   ./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run
   ```
3. Open http://localhost:8080. The `campus_events` database, its tables and demo data are created automatically.

| Demo account | Login ID | Password |
|---|---|---|
| Admin | Admin | Admin123 |
| Faculty | Faculty | Faculty123 |
| Student | User | User1234 |

The demo data includes an event happening **today** ("AI & Careers Seminar") to try QR check-in, a nearly
full workshop with a waitlist, past events with feedback, and an event waiting for approval.

### Configuration (environment variables)

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:mysql://localhost:3306/campus_events?...` | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `root` / *(empty)* | Database credentials |
| `SPRING_PROFILES_ACTIVE` | `mariadb` | Use `mysql` when running on MySQL 8 (the default profile targets XAMPP's MariaDB) |
| `MAIL_ENABLED` | `false` | When false, emails are written to the log instead of being sent |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | Gmail SMTP | SMTP settings (for Gmail use an App Password) |
| `APP_BASE_URL` | `http://localhost:8080` | Used in emails and QR codes |
| `SEED_DEMO_DATA` | `true` | Insert demo data when the database is empty |

> Phone cameras can only be used for scanning on `https://` or `localhost`. Scanning a ticket with a phone's
> camera app opens the check-in link directly. Set `APP_BASE_URL` to an address the phone can reach.

### Live deployment (Vercel + Neon Postgres)
The hosted copy runs as a container on Vercel (`Dockerfile.vercel`) with a free **Neon Postgres** database from the Vercel Marketplace. Local development still uses MySQL/MariaDB.

- `SPRING_PROFILES_ACTIVE=postgres` turns on `application-postgres.properties`, which reads the `PGHOST_UNPOOLED`, `PGDATABASE`, `PGUSER` and `PGPASSWORD` variables Neon adds to the Vercel project.
- PostgreSQL has its own copy of the schema in `db/migration-postgresql`; keep it in step with `db/migration` when tables change.
- Login sessions are stored in the database (Spring Session JDBC, `SPRING_SESSION` tables from migration V2), so every running instance shares them and logins survive restarts.
- Every push to `main` deploys automatically.

## Tests

```bash
./mvnw test
```

Unit tests (JUnit 5, Mockito, AssertJ, with a fixed `Clock`) cover the core rules: seat allocation, waitlist,
promotion on cancellation, duplicate and late registration, the check-in window, venue clashes, capacity limits,
the approval flow, change notifications and permissions.

---

Made by [Bishal Lamichhane](https://www.bishallamichhane.name.np)
