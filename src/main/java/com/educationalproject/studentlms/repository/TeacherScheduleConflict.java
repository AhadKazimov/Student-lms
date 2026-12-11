package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Teacher;

/** A teacher who already has a class at the time being booked. */
public record TeacherScheduleConflict(Teacher teacher, ClassSchedule existing) {
}
