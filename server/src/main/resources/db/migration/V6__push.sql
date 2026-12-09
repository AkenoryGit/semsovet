-- Тихие пуши (шаг 1.9б, architecture.md п. 3.4): токен телефона для FCM (Android) или APNs (iPhone).
-- NULL — не будить (пушей нет, человек вышел, Google или Apple сказали, что токен больше не действует).
ALTER TABLE device ADD COLUMN push_token TEXT;
CREATE INDEX device_push_token ON device (push_token) WHERE push_token IS NOT NULL;
