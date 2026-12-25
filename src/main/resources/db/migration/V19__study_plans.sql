-- The most credits a student may take in the semester (NULL: no limit).
ALTER TABLE `semesters` ADD COLUMN `credit_limit` int DEFAULT 19 AFTER `drop_deadline`;

-- A program's lists of courses to choose from, e.g. "Humanity".
CREATE TABLE `elective_lists` (
  `id` int NOT NULL AUTO_INCREMENT,
  `specialization_id` int NOT NULL,
  `name` varchar(100) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_elective_lists_name` (`specialization_id`,`name`),
  CONSTRAINT `fk_elective_lists_specialization` FOREIGN KEY (`specialization_id`) REFERENCES `specializations` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `elective_list_courses` (
  `elective_list_id` int NOT NULL,
  `course_id` int NOT NULL,
  PRIMARY KEY (`elective_list_id`,`course_id`),
  KEY `idx_elective_list_courses_course` (`course_id`),
  CONSTRAINT `fk_elective_list_courses_list` FOREIGN KEY (`elective_list_id`) REFERENCES `elective_lists` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_elective_list_courses_course` FOREIGN KEY (`course_id`) REFERENCES `courses` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- A program's study plan: in each term, fixed courses and choices from an elective list (exactly one of the two).
CREATE TABLE `study_plan_items` (
  `id` int NOT NULL AUTO_INCREMENT,
  `specialization_id` int NOT NULL,
  `study_year` int NOT NULL,
  `season` varchar(10) NOT NULL,
  `course_id` int DEFAULT NULL,
  `elective_list_id` int DEFAULT NULL,
  `credits` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_study_plan_items_course` (`specialization_id`,`course_id`),
  KEY `idx_study_plan_items_course` (`course_id`),
  KEY `idx_study_plan_items_list` (`elective_list_id`),
  CONSTRAINT `fk_study_plan_items_specialization` FOREIGN KEY (`specialization_id`) REFERENCES `specializations` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_study_plan_items_course` FOREIGN KEY (`course_id`) REFERENCES `courses` (`id`),
  CONSTRAINT `fk_study_plan_items_list` FOREIGN KEY (`elective_list_id`) REFERENCES `elective_lists` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
