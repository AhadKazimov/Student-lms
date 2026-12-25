package com.educationalproject.studentlms.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import java.util.List;
import com.educationalproject.studentlms.entity.CourseSection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CourseSectionRepository extends JpaRepository<CourseSection, Integer> {

    /** Loads the section with a row lock, so concurrent enrollments cannot exceed its capacity. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select cs from CourseSection cs where cs.id = :id")
    Optional<CourseSection> findByIdForUpdate(@Param("id") Integer id);

    @Query("""
            select cs from CourseSection cs
            join fetch cs.course c
            join fetch cs.semester s
            where (:semesterId is null or s.id = :semesterId)
              and (:courseId is null or c.id = :courseId)
            order by s.id desc, c.courseCode, cs.sectionCode
            """)
    List<CourseSection> findForAdmin(@Param("semesterId") Integer semesterId, @Param("courseId") Integer courseId);

    /**
     * One page of sections, newest semester first. Every filter is optional: teacherId keeps sections that
     * teacher teaches; query matches the course code or name, or "CS101-A".
     */
    @Query(value = """
            select cs from CourseSection cs
            join fetch cs.course c
            join fetch cs.semester s
            where (:semesterId is null or s.id = :semesterId)
              and (:courseId is null or c.id = :courseId)
              and (:teacherId is null or exists (select 1 from TeacherCourseSection t
                                                  where t.courseSection = cs and t.teacher.id = :teacherId))
              and (:query is null
                   or locate(lower(:query), lower(c.courseCode)) > 0
                   or locate(lower(:query), lower(c.courseName)) > 0
                   or locate(lower(:query), lower(concat(c.courseCode, '-', cs.sectionCode))) > 0)
            order by s.startDate desc, s.id desc, c.courseCode, cs.sectionCode, cs.id
            """, countQuery = """
            select count(cs) from CourseSection cs
            join cs.course c
            join cs.semester s
            where (:semesterId is null or s.id = :semesterId)
              and (:courseId is null or c.id = :courseId)
              and (:teacherId is null or exists (select 1 from TeacherCourseSection t
                                                  where t.courseSection = cs and t.teacher.id = :teacherId))
              and (:query is null
                   or locate(lower(:query), lower(c.courseCode)) > 0
                   or locate(lower(:query), lower(c.courseName)) > 0
                   or locate(lower(:query), lower(concat(c.courseCode, '-', cs.sectionCode))) > 0)
            """)
    Page<CourseSection> searchForAdmin(@Param("semesterId") Integer semesterId, @Param("courseId") Integer courseId,
                                       @Param("teacherId") Integer teacherId, @Param("query") String query,
                                       Pageable pageable);

    /** The semesters that have sections open for enrollment, newest first. */
    @Query("""
            select s from Semester s
            where exists (select 1 from CourseSection cs where cs.semester = s and upper(cs.status) = 'ACTIVE')
            order by s.startDate desc, s.id desc
            """)
    java.util.List<com.educationalproject.studentlms.entity.Semester> findOpenSemesters();

    /**
     * One page of the sections students can enroll in (status ACTIVE); query matches the course code or name.
     * With joinableBy (a student id), only those that student could join now: a free seat, grades still open, never
     * enrolled in it, not in another section of the course that semester, no time clash, not passed with C or better
     * before, and within the semester's credit limit. These are the rules enrolling itself checks
     * (StudentEnrollmentService, EnrollmentRules). Within a semester, first the courses the student's study plan has
     * for it (planned, as "courseId/semesterId"), then those to repeat, electives, and later ones of the plan; none
     * of these lists may be empty (see StudyPlanService.Suggestions).
     */
    @Query(value = """
            select cs from CourseSection cs
            join fetch cs.course c
            join fetch cs.semester s
            where upper(cs.status) = 'ACTIVE'
              and (:semesterId is null or s.id = :semesterId)
              and (:query is null
                   or locate(lower(:query), lower(c.courseCode)) > 0
                   or locate(lower(:query), lower(c.courseName)) > 0)
              and (:joinableBy is null or (
                   cs.gradesSubmittedAt is null
                   and (cs.capacity is null or cs.capacity >
                        (select count(e) from Enrollment e where e.courseSection = cs and e.status = 'ACTIVE'))
                   and not exists (select 1 from Enrollment e
                                   where e.student.id = :joinableBy and e.courseSection = cs)
                   and not exists (select 1 from Enrollment e
                                   where e.student.id = :joinableBy and e.status = 'ACTIVE'
                                     and e.courseSection.course = c and e.courseSection.semester = s)
                   and not exists (select 1 from ClassSchedule a, ClassSchedule b, Enrollment e
                                   where a.courseSection = cs
                                     and e.student.id = :joinableBy and e.status = 'ACTIVE'
                                     and b.courseSection = e.courseSection
                                     and (b.courseSection.status is null or b.courseSection.status <> 'CANCELLED')
                                     and b.courseSection.semester = s
                                     and b.dayOfWeek = a.dayOfWeek
                                     and b.startTime < a.endTime and b.endTime > a.startTime)
                   and not exists (select 1 from Enrollment e
                                   where e.student.id = :joinableBy and e.courseSection.course = c
                                     and e.status <> 'DROPPED' and e.finalGrade is not null
                                     and e.letterGrade in ('A', 'B', 'C')
                                     and e.courseSection.gradesSubmittedAt is not null)
                   and not exists (select 1 from Course pc join pc.prerequisites p
                                   where pc = c and not exists (select 1 from Enrollment e
                                       where e.student.id = :joinableBy and e.courseSection.course = p
                                         and ((e.status <> 'DROPPED' and e.finalGrade is not null
                                               and e.letterGrade <> 'F' and e.courseSection.gradesSubmittedAt is not null)
                                           or (e.status = 'ACTIVE' and e.courseSection.gradesSubmittedAt is null
                                               and (e.courseSection.status is null or e.courseSection.status <> 'CANCELLED')
                                               and e.courseSection.semester.startDate < s.startDate))))
                   and (s.creditLimit is null or s.creditLimit >= coalesce(c.credits, 0) +
                        (select coalesce(sum(e.courseSection.course.credits), 0) from Enrollment e
                         where e.student.id = :joinableBy and e.status = 'ACTIVE' and e.courseSection.semester = s
                           and (e.courseSection.status is null or e.courseSection.status <> 'CANCELLED')))))
            order by s.startDate desc, s.id desc,
                     case when concat(cast(c.id as string), '/', cast(s.id as string)) in :planned then 0
                          when c.id in :repeat then 1
                          when c.id in :elective then 2
                          when c.id in :later then 3
                          else 4 end,
                     c.courseCode, cs.sectionCode, cs.id
            """, countQuery = """
            select count(cs) from CourseSection cs
            join cs.course c
            join cs.semester s
            where upper(cs.status) = 'ACTIVE'
              and (:semesterId is null or s.id = :semesterId)
              and (:query is null
                   or locate(lower(:query), lower(c.courseCode)) > 0
                   or locate(lower(:query), lower(c.courseName)) > 0)
              and (:joinableBy is null or (
                   cs.gradesSubmittedAt is null
                   and (cs.capacity is null or cs.capacity >
                        (select count(e) from Enrollment e where e.courseSection = cs and e.status = 'ACTIVE'))
                   and not exists (select 1 from Enrollment e
                                   where e.student.id = :joinableBy and e.courseSection = cs)
                   and not exists (select 1 from Enrollment e
                                   where e.student.id = :joinableBy and e.status = 'ACTIVE'
                                     and e.courseSection.course = c and e.courseSection.semester = s)
                   and not exists (select 1 from ClassSchedule a, ClassSchedule b, Enrollment e
                                   where a.courseSection = cs
                                     and e.student.id = :joinableBy and e.status = 'ACTIVE'
                                     and b.courseSection = e.courseSection
                                     and (b.courseSection.status is null or b.courseSection.status <> 'CANCELLED')
                                     and b.courseSection.semester = s
                                     and b.dayOfWeek = a.dayOfWeek
                                     and b.startTime < a.endTime and b.endTime > a.startTime)
                   and not exists (select 1 from Enrollment e
                                   where e.student.id = :joinableBy and e.courseSection.course = c
                                     and e.status <> 'DROPPED' and e.finalGrade is not null
                                     and e.letterGrade in ('A', 'B', 'C')
                                     and e.courseSection.gradesSubmittedAt is not null)
                   and not exists (select 1 from Course pc join pc.prerequisites p
                                   where pc = c and not exists (select 1 from Enrollment e
                                       where e.student.id = :joinableBy and e.courseSection.course = p
                                         and ((e.status <> 'DROPPED' and e.finalGrade is not null
                                               and e.letterGrade <> 'F' and e.courseSection.gradesSubmittedAt is not null)
                                           or (e.status = 'ACTIVE' and e.courseSection.gradesSubmittedAt is null
                                               and (e.courseSection.status is null or e.courseSection.status <> 'CANCELLED')
                                               and e.courseSection.semester.startDate < s.startDate))))
                   and (s.creditLimit is null or s.creditLimit >= coalesce(c.credits, 0) +
                        (select coalesce(sum(e.courseSection.course.credits), 0) from Enrollment e
                         where e.student.id = :joinableBy and e.status = 'ACTIVE' and e.courseSection.semester = s
                           and (e.courseSection.status is null or e.courseSection.status <> 'CANCELLED')))))
            """)
    Page<CourseSection> searchOpen(@Param("semesterId") Integer semesterId, @Param("query") String query,
                                   @Param("joinableBy") Integer joinableBy,
                                   @Param("planned") java.util.Collection<String> planned,
                                   @Param("repeat") java.util.Collection<Integer> repeat,
                                   @Param("elective") java.util.Collection<Integer> elective,
                                   @Param("later") java.util.Collection<Integer> later,
                                   Pageable pageable);

    boolean existsByCourseId(Integer courseId);

    boolean existsByCourseIdAndSemesterIdAndSectionCodeIgnoreCase(Integer courseId, Integer semesterId, String sectionCode);

    boolean existsBySemesterId(Integer semesterId);
}
