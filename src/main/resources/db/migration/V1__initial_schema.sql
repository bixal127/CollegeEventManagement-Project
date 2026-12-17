CREATE TABLE users (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(150) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    department    VARCHAR(100),
    phone         VARCHAR(20),
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    DATETIME     NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE venues (
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    name     VARCHAR(100) NOT NULL,
    location VARCHAR(200),
    capacity INT          NOT NULL,
    active   BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_venues_name UNIQUE (name)
);

CREATE TABLE events (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    title                 VARCHAR(150) NOT NULL,
    description           TEXT         NOT NULL,
    category              VARCHAR(30)  NOT NULL,
    venue_id              BIGINT       NOT NULL,
    start_time            DATETIME     NOT NULL,
    end_time              DATETIME     NOT NULL,
    registration_deadline DATETIME     NOT NULL,
    capacity              INT          NOT NULL,
    status                VARCHAR(20)  NOT NULL,
    rejection_reason      VARCHAR(500),
    reminder_sent         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_by            BIGINT       NOT NULL,
    created_at            DATETIME     NOT NULL,
    updated_at            DATETIME     NOT NULL,
    CONSTRAINT fk_events_venue   FOREIGN KEY (venue_id)   REFERENCES venues (id),
    CONSTRAINT fk_events_creator FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT chk_events_time   CHECK (end_time > start_time),
    CONSTRAINT chk_events_cap    CHECK (capacity > 0)
);
CREATE INDEX idx_events_venue_time   ON events (venue_id, start_time, end_time);
CREATE INDEX idx_events_status_start ON events (status, start_time);

CREATE TABLE registrations (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id      BIGINT      NOT NULL,
    user_id       BIGINT      NOT NULL,
    status        VARCHAR(20) NOT NULL,
    qr_token      VARCHAR(64),
    registered_at DATETIME    NOT NULL,
    checked_in_at DATETIME,
    CONSTRAINT uk_registrations_event_user UNIQUE (event_id, user_id),
    CONSTRAINT uk_registrations_qr_token   UNIQUE (qr_token),
    CONSTRAINT fk_registrations_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_registrations_user  FOREIGN KEY (user_id)  REFERENCES users (id)  ON DELETE CASCADE
);
CREATE INDEX idx_registrations_event_status ON registrations (event_id, status, registered_at);

CREATE TABLE feedback (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id   BIGINT   NOT NULL,
    user_id    BIGINT   NOT NULL,
    rating     INT      NOT NULL,
    comment    VARCHAR(1000),
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_feedback_event_user UNIQUE (event_id, user_id),
    CONSTRAINT chk_feedback_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT fk_feedback_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_feedback_user  FOREIGN KEY (user_id)  REFERENCES users (id)  ON DELETE CASCADE
);

CREATE TABLE notifications (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT        NOT NULL,
    event_id   BIGINT,
    type       VARCHAR(30)   NOT NULL,
    title      VARCHAR(150)  NOT NULL,
    message    VARCHAR(1000) NOT NULL,
    is_read    BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at DATETIME      NOT NULL,
    CONSTRAINT fk_notifications_user  FOREIGN KEY (user_id)  REFERENCES users (id)  ON DELETE CASCADE,
    CONSTRAINT fk_notifications_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE SET NULL
);
CREATE INDEX idx_notifications_user ON notifications (user_id, is_read, created_at);
