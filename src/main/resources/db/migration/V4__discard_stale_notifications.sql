ALTER TABLE notifications DROP CONSTRAINT notifications_status_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_status_check CHECK (status IN ('PENDING', 'SENT', 'DISCARDED'));
DROP INDEX notifications_hike_reminder;
CREATE UNIQUE INDEX notifications_hike_reminder ON notifications(hike_id, recipient_id)
    WHERE type = 'HIKE_REMINDER' AND status <> 'DISCARDED';
