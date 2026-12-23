package com.educationalproject.studentlms.repository;

import java.util.Collection;
import com.educationalproject.studentlms.entity.ClassSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalTime;
import java.util.List;

public interface ClassScheduleRepository extends JpaRepository<ClassSchedule, Integer> {

    /**
     * Schedules in the same room, on the same day and in the same semester whose time overlaps
     * [start, end). Cancelled sections do not meet, so they do not count. Back-to-back classes (one ends when the next starts) do not overlap.
     */
    @Query("""
            select cs from ClassSchedule cs
            where cs.classroom.id = :classroomId
              and cs.dayOfWeek = :dayOfWeek
              and cs.courseSection.semester.id = :semesterId
              and (cs.courseSection.status is null or cs.courseSection.status <> 'CANCELLED')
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
     * on the same day, overlapping [start, end). Cancelled sections do not count.
     */
    @Query("""
            select new com.educationalproject.studentlms.repository.TeacherScheduleConflict(other.teacher, cs)
            from ClassSchedule cs, TeacherCourseSection other, TeacherCourseSection mine
            where mine.courseSection.id = :sectionId
              and other.teacher = mine.teacher
              and other.courseSection = cs.courseSection
              and cs.courseSection.id <> :sectionId
              and cs.courseSection.semester.id = :semesterId
              and (cs.courseSection.status is null or cs.courseSection.status <> 'CANCELLED')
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
     * schedules against the teacher's classes in other, not cancelled sections of the same semester.
     */
    @Query("""
            select new com.educationalproject.studentlms.repository.ScheduleClash(a, b)
            from ClassSchedule a, ClassSchedule b, TeacherCourseSection t
            where a.courseSection.id = :sectionId
              and t.teacher.id = :teacherId
              and b.courseSection = t.courseSection
              and b.courseSection.id <> :sectionId
              and (b.courseSection.status is null or b.courseSection.status <> 'CANCELLED')
              and b.courseSection.semester = a.courseSection.semester
              and b.dayOfWeek = a.dayOfWeek
              and b.startTime < a.endTime
              and b.endTime > a.startTime
            order by a.startTime
            """)
    List<ScheduleClash> findAssignmentClashes(@Param("teacherId") Integer teacherId,
                                              @Param("sectionId") Integer sectionId);

    /**
     * Pairs of overlapping classes if the student joined the section: the section's own schedules against the
     * classes of the other non-cancelled sections they are actively enrolled in, in the same semester.
     * Back-to-back classes do not overlap.
     */
    @Query("""
            select new com.educationalproject.studentlms.repository.ScheduleClash(a, b)
            from ClassSchedule a, ClassSchedule b, Enrollment e
            where a.courseSection.id = :sectionId
              and e.student.id = :studentId
              and e.status = 'ACTIVE'
              and b.courseSection = e.courseSection
              and b.courseSection.id <> :sectionId
              and (b.courseSection.status is null or b.courseSection.status <> 'CANCELLED')
              and b.courseSection.semester = a.courseSection.semester
              and b.dayOfWeek = a.dayOfWeek
              and b.startTime < a.endTime
              and b.endTime > a.startTime
            order by a.startTime
            """)
    List<ScheduleClash> findStudentClashes(@Param("studentId") Integer studentId,
                                           @Param("sectionId") Integer sectionId);

    /**
     * Active students of the section who have a class of another, not cancelled section of the semester on that day,
     * overlapping [start, end).
     */
    @Query("""
            select distinct mine.student.id
            from Enrollment mine, Enrollment other, ClassSchedule cs
            where mine.courseSection.id = :sectionId
              and mine.status = 'ACTIVE'
              and other.student = mine.student
              and other.status = 'ACTIVE'
              and other.courseSection.id <> :sectionId
              and cs.courseSection = other.courseSection
              and (cs.courseSection.status is null or cs.courseSection.status <> 'CANCELLED')
              and cs.courseSection.semester.id = :semesterId
              and cs.dayOfWeek = :dayOfWeek
              and cs.startTime < :end
              and cs.endTime > :start
            """)
    List<Integer> findStudentsBusyAt(@Param("sectionId") Integer sectionId,
                                     @Param("semesterId") Integer semesterId,
                                     @Param("dayOfWeek") String dayOfWeek,
                                     @Param("start") LocalTime start,
                                     @Param("end") LocalTime end);

    /** Weekly classes of every non-cancelled section the student is actively enrolled in, optionally for one semester. */
    @Query("""
            select cs from ClassSchedule cs
            join fetch cs.courseSection sec
            join fetch sec.course
            join fetch sec.semester
            join fetch cs.classroom room
            join fetch room.building
            where exists (
                select 1 from Enrollment e
                where e.courseSection = sec
                  and e.student.id = :studentId
                  and e.status = 'ACTIVE')
              and (sec.status is null or sec.status <> 'CANCELLED')
              and (:semesterId is null or sec.semester.id = :semesterId)
            """)
    List<ClassSchedule> findWeeklyScheduleForStudent(@Param("studentId") Integer studentId,
                                                     @Param("semesterId") Integer semesterId);

    @Query("""
            select cs from ClassSchedule cs
            join fetch cs.courseSection sec
            join fetch sec.course
            join fetch sec.semester sem
            join fetch cs.classroom room
            join fetch room.building
            where (:semesterId is null or sem.id = :semesterId)
              and (:sectionId is null or sec.id = :sectionId)
              and (:classroomId is null or room.id = :classroomId)
            """)
    List<ClassSchedule> findForAdmin(@Param("semesterId") Integer semesterId,
                                     @Param("sectionId") Integer sectionId,
                                     @Param("classroomId") Integer classroomId);

    boolean existsByCourseSectionId(Integer courseSectionId);

    boolean existsByClassroomId(Integer classroomId);

    /** Class times of the given sections, with room and building loaded. */
    @Query("""
            select cs from ClassSchedule cs
            join fetch cs.classroom room
            join fetch room.building
            where cs.courseSection.id in :sectionIds
            """)
    List<ClassSchedule> findWithRoomBySectionIds(@Param("sectionIds") Collection<Integer> sectionIds);
}
