--liquibase formatted sql
--changeset urokplan:billing-002-events
CREATE TABLE billing.attendance_versions (
    lesson_id UUID NOT NULL,
    student_id UUID NOT NULL,
    version BIGINT NOT NULL,
    PRIMARY KEY (lesson_id, student_id)
);
CREATE TABLE billing.processed_events (
    event_id UUID PRIMARY KEY
);
