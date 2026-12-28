package com.educationalproject.studentlms.dto;

import com.educationalproject.studentlms.entity.StudyPlanItem.Season;

import java.util.List;

/** A program's study plan, alone (for staff to edit) or with one student's progress through it. */
public final class StudyPlanViews {

    private StudyPlanViews() {
    }

    /** Where a student stands with a course. Null in a plan without a student. */
    public enum Progress { PASSED, TAKING, FAILED, TODO }

    /** A program and the size of its plan (0 credits: no plan yet). */
    public record Program(Integer id, String code, String name, int credits) {
    }

    public record PlanCourse(Integer courseId, String courseCode, String courseName, Integer credits,
                             Progress status, String letterGrade, String semester,
                             // Codes of the courses to pass first.
                             List<String> prerequisites) {
    }

    /**
     * A line of the plan: a course, or a choice from a list (listName set). A student's choice shows the course
     * they chose, once they have.
     */
    public record PlanItem(Integer id, Integer listId, String listName, int credits, PlanCourse course, Progress status) {
    }

    /** current: the student's term today. */
    public record PlanTerm(int year, Season season, int credits, boolean current, List<PlanItem> items) {
    }

    public record CourseList(Integer id, String name, List<PlanCourse> courses) {
    }

    /** others: the student's courses outside the plan; they do not count towards its credits.
     * yearOfStudy: the year the student is in now, or null (see StudyYear). */
    public record StudyPlan(Integer programId, String programCode, String programName, int totalCredits,
                            int earnedCredits, int takingCredits, List<PlanTerm> terms, List<CourseList> lists,
                            List<PlanCourse> others, Integer yearOfStudy) {
    }

    /** Adds a line: courseId, or listId with the credits to choose from it. */
    public record AddItem(Integer year, String season, Integer courseId, Integer listId, Integer credits) {
    }

    public record AddList(String name) {
    }

    public record AddCourse(Integer courseId) {
    }
}
