-- Who changed what and when. Written by the app in the same transaction as the change it records.
-- No foreign keys on purpose: entries must outlive the users, sections and records they mention.
CREATE TABLE `audit_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(3) NOT NULL,
  `actor_user_id` int DEFAULT NULL,
  `actor_email` varchar(150) DEFAULT NULL,
  `actor_role` varchar(20) DEFAULT NULL,
  `action` varchar(50) NOT NULL,
  `entity_type` varchar(40) NOT NULL,
  `entity_id` int DEFAULT NULL,
  `course_section_id` int DEFAULT NULL,
  `subject_user_id` int DEFAULT NULL,
  `details` text,
  `reason` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_audit_created` (`created_at`),
  KEY `idx_audit_section` (`course_section_id`, `created_at`),
  KEY `idx_audit_actor` (`actor_user_id`, `created_at`),
  KEY `idx_audit_subject` (`subject_user_id`, `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
