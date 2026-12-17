package com.campusevents.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "registrations")
public class Registration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id")
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RegistrationStatus status;

    /** Secret token encoded in the attendee's QR ticket. Only set while the user holds a seat. */
    @Column(name = "qr_token", unique = true, length = 64)
    private String qrToken;

    /** When the user (re-)joined; also decides waitlist order. */
    @Column(name = "registered_at", nullable = false)
    private LocalDateTime registeredAt;

    @Column(name = "checked_in_at")
    private LocalDateTime checkedInAt;

    protected Registration() {
    }

    public Registration(Event event, User user) {
        this.event = event;
        this.user = user;
    }

    /** Gives the user a seat and a fresh QR ticket. */
    public void confirmSeat() {
        this.status = RegistrationStatus.REGISTERED;
        this.qrToken = UUID.randomUUID().toString().replace("-", "");
    }

    public void waitlist() {
        this.status = RegistrationStatus.WAITLISTED;
        this.qrToken = null;
    }

    public void cancel() {
        this.status = RegistrationStatus.CANCELLED;
        this.qrToken = null;
    }

    public void markAttended(LocalDateTime when) {
        this.status = RegistrationStatus.ATTENDED;
        this.checkedInAt = when;
    }

    public Long getId() { return id; }
    public Event getEvent() { return event; }
    public User getUser() { return user; }
    public RegistrationStatus getStatus() { return status; }
    public String getQrToken() { return qrToken; }
    public LocalDateTime getRegisteredAt() { return registeredAt; }
    public void setRegisteredAt(LocalDateTime registeredAt) { this.registeredAt = registeredAt; }
    public LocalDateTime getCheckedInAt() { return checkedInAt; }
}
