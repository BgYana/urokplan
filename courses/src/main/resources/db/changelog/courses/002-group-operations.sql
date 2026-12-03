--liquibase formatted sql
--changeset urokplan:courses-002-group-operations
CREATE TABLE courses.group_operations (
    id UUID PRIMARY KEY,
    course_id UUID NOT NULL,
    student_id UUID NOT NULL,
    target_id UUID NOT NULL,
    kind TEXT NOT NULL,
    price_minor BIGINT NOT NULL,
    membership_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    status TEXT NOT NULL DEFAULT 'PENDING'
);
CREATE INDEX group_operations_pending ON courses.group_operations(course_id) WHERE status = 'PENDING';
