-- The university's own rules (passing, absences, second exams, ...) as one text that staff write. Students read it, and
-- the assistant answers from it. One row, id 1; an empty text means nobody has written the rules yet.
CREATE TABLE `university_rules` (
  `id` int NOT NULL,
  `text` text NOT NULL,
  `updated_at` datetime DEFAULT NULL,
  `version` int NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO `university_rules` (`id`, `text`) VALUES (1, '');
