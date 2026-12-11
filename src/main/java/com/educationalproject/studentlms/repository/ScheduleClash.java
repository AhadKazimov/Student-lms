package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.ClassSchedule;

/** Two schedules that overlap: one of the section being assigned, one the teacher already has. */
public record ScheduleClash(ClassSchedule sectionSchedule, ClassSchedule teacherSchedule) {
}
