INSERT INTO app_setting (key, value) VALUES ('notify.reservation-approved', 'true')
ON CONFLICT (key) DO NOTHING;
