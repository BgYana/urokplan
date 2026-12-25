--liquibase formatted sql
--changeset urokplan:courses-003-group-operation-attempts
ALTER TABLE courses.group_operations ADD COLUMN last_attempt_at TIMESTAMPTZ NULL;
CREATE INDEX group_operations_retry_order ON courses.group_operations(last_attempt_at NULLS FIRST, created_at, id)
    WHERE status = 'PENDING';
