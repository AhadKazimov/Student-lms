-- Files a student hands in with their work. The content has its own table, so lists of submissions never load it.
CREATE TABLE `submission_files` (
  `id` int NOT NULL AUTO_INCREMENT,
  `submission_id` int NOT NULL,
  `file_name` varchar(200) NOT NULL,
  `size_bytes` int NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_submission_files_submission` (`submission_id`),
  CONSTRAINT `fk_submission_files_submission` FOREIGN KEY (`submission_id`) REFERENCES `submissions` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `submission_file_contents` (
  `file_id` int NOT NULL,
  `content` mediumblob NOT NULL,
  PRIMARY KEY (`file_id`),
  CONSTRAINT `fk_submission_file_contents_file` FOREIGN KEY (`file_id`) REFERENCES `submission_files` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
