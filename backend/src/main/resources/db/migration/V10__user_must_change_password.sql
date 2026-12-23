ALTER TABLE users
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE users
   SET must_change_password = TRUE
 WHERE email = 'admin@bringover.app';
