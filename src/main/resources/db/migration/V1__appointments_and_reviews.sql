-- booking_db: резервации + история на статуси + отзиви (REZERV.md §3)
-- salon_id / staff_id / service_id са без FK — живеят в business_db.

CREATE TABLE appointments (
    id               BIGSERIAL PRIMARY KEY,
    salon_id         BIGINT       NOT NULL,
    staff_id         BIGINT       NOT NULL,
    service_id       BIGINT       NOT NULL,
    client_user_id   BIGINT       NOT NULL,
    starts_at        TIMESTAMPTZ  NOT NULL,
    ends_at          TIMESTAMPTZ  NOT NULL,
    status           VARCHAR(32)  NOT NULL,
    price_snapshot   NUMERIC(12, 2) NOT NULL,
    client_note      VARCHAR(1000),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_appointments_time CHECK (ends_at > starts_at),
    CONSTRAINT chk_appointments_status CHECK (
        status IN ('BOOKED', 'COMPLETED', 'NO_SHOW', 'CANCELLED')
    )
);

CREATE INDEX idx_appointments_staff_starts ON appointments (staff_id, starts_at);
CREATE INDEX idx_appointments_salon_starts ON appointments (salon_id, starts_at);
CREATE INDEX idx_appointments_client ON appointments (client_user_id, starts_at);

CREATE TABLE appointment_status_history (
    id               BIGSERIAL PRIMARY KEY,
    appointment_id   BIGINT       NOT NULL REFERENCES appointments (id),
    old_status       VARCHAR(32),
    new_status       VARCHAR(32)  NOT NULL,
    changed_by       BIGINT       NOT NULL,
    changed_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_appointment_status_history_appt
    ON appointment_status_history (appointment_id, changed_at);

CREATE TABLE reviews (
    id               BIGSERIAL PRIMARY KEY,
    appointment_id   BIGINT       NOT NULL UNIQUE REFERENCES appointments (id),
    salon_id         BIGINT       NOT NULL,
    client_user_id   BIGINT       NOT NULL,
    rating           SMALLINT     NOT NULL,
    comment          VARCHAR(2000),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_reviews_rating CHECK (rating BETWEEN 1 AND 5)
);
