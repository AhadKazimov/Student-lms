package com.educationalproject.studentlms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One line of a program's study plan: a fixed course, or a choice from an elective list (exactly one of the two). */
@Entity
@Table(name = "study_plan_items")
@Getter
@Setter
@NoArgsConstructor
public class StudyPlanItem {

    /** The terms of a study year, in order. */
    public enum Season { FALL, SPRING, SUMMER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "specialization_id", nullable = false)
    private Specialization specialization;

    /** 1 is the first year. */
    @Column(name = "study_year", nullable = false)
    private Integer studyYear;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, columnDefinition = "varchar(10)")
    private Season season;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "elective_list_id")
    private ElectiveList electiveList;

    /** How many credits to choose from the list; null for a fixed course, which has its own. */
    private Integer credits;

    /** The course's credits, or those to choose. */
    public int planCredits() {
        Integer own = course != null ? course.getCredits() : credits;
        return own == null ? 0 : own;
    }

    /** Terms counted from the start of the program: 0 is the first fall. */
    public int term() {
        return termOf(studyYear, season);
    }

    public static int termOf(int year, Season season) {
        return (year - 1) * Season.values().length + season.ordinal();
    }
}
