package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.ClassSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalTime;
import java.util.List;

public interface ClassScheduleRepository extends JpaRepository<ClassSchedule, Integer> {

    /**
     * Schedules in the same room, on the same day and in the same semester whose time overlaps
     * [start, end). Back-to-back classes (one ends when the next starts) do not overlap.
     */
    @Query("""
            select cs from ClassSchedule cs
            where cs.classroom.id = :classroomId
              and cs.dayOfWeek = :dayOfWeek
              and cs.courseSection.semester.id = :semesterId
              and cs.startTime < :end
              and cs.endTime > :start
            order by cs.startTime
            """)
    List<ClassSchedule> findRoomConflicts(@Param("classroomId") Integer classroomId,
                                          @Param("dayOfWeek") String dayOfWeek,
                                          @Param("semesterId") Integer semesterId,
                                          @Param("start") LocalTime start,
                                          @Param("end") LocalTime end);

    /** Schedules of the same section on the same day that overlap [start, end), in any room. */
    @Query("""
            select cs from ClassSchedule cs
            where cs.courseSection.id = :sectionId
              and cs.dayOfWeek = :dayOfWeek
              and cs.startTime < :end
              and cs.endTime > :start
            order by cs.startTime
            """)
    List<ClassSchedule> findSectionConflicts(@Param("sectionId") Integer sectionId,
                                             @Param("dayOfWeek") String dayOfWeek,
                                             @Param("start") LocalTime start,
                                             @Param("end") LocalTime end);

    /**
     * For every teacher of the given section: their classes in other sections of the same semester,
     * on the same day, overlapping [start, end).
     */
    @Query("""
            select new com.educationalproject.studentlms.repository.TeacherScheduleConflict(other.teacher, cs)
            from ClassSchedule cs, TeacherCourseSection other, TeacherCourseSection mine
            where mine.courseSection.id = :sectionId
              and other.teacher = mine.teacher
              and other.courseSection = cs.courseSection
              and cs.courseSection.id <> :sectionId
              and cs.courseSection.semester.id = :semesterId
              and cs.dayOfWeek = :dayOfWeek
              and cs.startTime < :end
              and cs.endTime > :start
            order by cs.startTime
            """)
    List<TeacherScheduleConflict> findTeacherConflicts(@Param("sectionId") Integer sectionId,
                                                       @Param("semesterId") Integer semesterId,
                                                       @Param("dayOfWeek") String dayOfWeek,
                                                       @Param("start") LocalTime start,
                                                       @Param("end") LocalTime end);

    /**
     * Pairs of overlapping classes if the teacher were assigned to the section: the section's own
     * schedules against the teacher's classes in other sections of the same semester.
     */
    @Query("""
            select new com.educationalproject.studentlms.repository.ScheduleClash(a, b)
            from ClassSchedule a, ClassSchedule b, TeacherCourseSection t
            where a.courseSection.id = :sectionId
              and t.teacher.id = :teacherId
              and b.courseSection = t.courseSection
              and b.courseSection.id <> :sectionId
              and b.courseSection.semester = a.courseSection.semester
              and b.dayOfWeek = a.dayOfWeek
              and b.startTime < a.endTime
              and b.endTime > a.startTime
            order by a.startTime
            """)
    List<ScheduleClash> findAssignmentClashes(@Param("teacherId") Integer teacherId,
                                              @Param("sectionId") Integer sectionId);
}
