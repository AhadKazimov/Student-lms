-- Departments and specializations can now be edited in the app, so they get a version like every other editable
-- record (see V5): a save that starts from an older version is refused.
ALTER TABLE `departments` ADD COLUMN `version` int NOT NULL DEFAULT '0';
ALTER TABLE `specializations` ADD COLUMN `version` int NOT NULL DEFAULT '0';
