--liquibase formatted sql
--changeset urokplan:scheduling-002-events
ALTER TABLE scheduling.lesson_participants ADD COLUMN attendance_version BIGINT NOT NULL DEFAULT 0;
CREATE TABLE scheduling.attendance_outbox (
    sequence BIGSERIAL PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    event_key TEXT NOT NULL,
    payload BYTEA NOT NULL,
    published BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE TABLE scheduling.group_command_receipts (
    operation_id UUID PRIMARY KEY,
    payload BYTEA NOT NULL,
    outcome TEXT NOT NULL
);
