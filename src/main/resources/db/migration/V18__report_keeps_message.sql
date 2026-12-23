-- What a message said when it was reported: its sender can still edit or delete it for some minutes after that.
-- Emptied once an admin has dealt with the report.
ALTER TABLE `message_reports`
  ADD COLUMN `reported_text` text,
  ADD COLUMN `reported_link` varchar(500) DEFAULT NULL;

UPDATE `message_reports` r JOIN `messages` m ON m.`id` = r.`message_id`
SET r.`reported_text` = m.`message_text`, r.`reported_link` = m.`file_url`
WHERE r.`outcome` IS NULL;
