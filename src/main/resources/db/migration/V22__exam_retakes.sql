-- A student who failed a course may take only its final exam again, once. The grade before it is kept.
CREATE TABLE `exam_retakes` (
  `id` int NOT NULL AUTO_INCREMENT,
  `enrollment_id` int NOT NULL,
  `assessment_id` int NOT NULL,
  `exam_at` datetime NOT NULL,
  `place` varchar(100) NOT NULL,
  `score` decimal(6,2) DEFAULT NULL,
  `previous_grade` decimal(5,2) DEFAULT NULL,
  `previous_letter` varchar(5) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_exam_retakes_enrollment` (`enrollment_id`),
  KEY `idx_exam_retakes_assessment` (`assessment_id`),
  CONSTRAINT `fk_exam_retakes_enrollment` FOREIGN KEY (`enrollment_id`) REFERENCES `enrollments` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_exam_retakes_assessment` FOREIGN KEY (`assessment_id`) REFERENCES `assessments` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
