-- A fourth role, REGISTRAR (office staff). Roles are stored as text, so only the column's description changes.
ALTER TABLE `users`
    MODIFY `role` varchar(20) NOT NULL COMMENT 'ADMIN, REGISTRAR, TEACHER, STUDENT';
