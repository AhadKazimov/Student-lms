package com.educationalproject.studentlms.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.educationalproject.studentlms.entity.Enrollment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Integer> {

    /** The student's active enrollments in other sections of the same course in the same semester. */
    @Query("""
            select e from Enrollment e
            join fetch e.courseSection sec
            join fetch sec.course
            where e.student.id = :studentId
              and e.status = 'ACTIVE'
              and sec.course.id = :courseId
              and sec.semester.id = :semesterId
              and sec.id <> :sectionId
            """)
    List<Enrollment> findActiveInOtherSectionsOfCourse(@Param("studentId") Integer studentId,
                                                       @Param("courseId") Integer courseId,
                                                       @Param("semesterId") Integer semesterId,
                                                       @Param("sectionId") Integer sectionId);

    /** Active enrollments of this student in sections whose final grades are not submitted yet. */
    @Query("""
            select count(e) from Enrollment e
            where e.student.id = :studentId and e.status = 'ACTIVE' and e.courseSection.gradesSubmittedAt is null
            """)
    long countUnfinishedByStudentId(@Param("studentId") Integer studentId);
    boolean existsByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);
    List<Enrollment> findByStudentId(Integer studentId);

    /** Everyone whose GPA may count this course: they were in a section of it whose final grades are submitted. */
    @Query("""
            select distinct e.student from Enrollment e
            where e.courseSection.course.id = :courseId and e.courseSection.gradesSubmittedAt is not null
            """)
    List<com.educationalproject.studentlms.entity.Student> findStudentsGradedInCourse(@Param("courseId") Integer courseId);

    Optional<Enrollment> findByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);
    /**
     * For a capacity check after locking the section (findByIdForUpdate), call this in a READ COMMITTED
     * transaction. Under MySQL's default REPEATABLE READ, the count would come from the snapshot taken at the
     * transaction's first read, before the lock was granted, and miss enrollments that other requests committed
     * while this one waited. The load test found sections over capacity that way.
     */
    boolean existsByStudentIdAndCourseSectionIdAndStatus(Integer studentId, Integer courseSectionId, String status);

    long countByCourseSectionIdAndStatus(Integer courseSectionId, String status);

    /** [courseSectionId, number of ACTIVE enrollments] for the given sections. */
    @Query("""
            select e.courseSection.id, count(e) from Enrollment e
            where e.courseSection.id in :sectionIds and e.status = 'ACTIVE'
            group by e.courseSection.id
            """)
    List<Object[]> countActiveBySection(@Param("sectionIds") Collection<Integer> sectionIds);

    boolean existsByCourseSectionId(Integer courseSectionId);

    /** The student's letter grades in the course from sections whose final grades are submitted. */
    @Query("""
            select e.letterGrade from Enrollment e
            where e.student.id = :studentId and e.courseSection.course.id = :courseId
              and e.status <> 'DROPPED' and e.finalGrade is not null and e.letterGrade is not null
              and e.courseSection.gradesSubmittedAt is not null
            """)
    List<String> findSubmittedLetters(@Param("studentId") Integer studentId, @Param("courseId") Integer courseId);

    /** The credits of everything the student is active in that semester, except cancelled sections. */
    @Query("""
            select coalesce(sum(c.credits), 0) from Enrollment e
            join e.courseSection sec
            join sec.course c
            where e.student.id = :studentId and e.status = 'ACTIVE' and sec.semester.id = :semesterId
              and (sec.status is null or sec.status <> 'CANCELLED')
            """)
    long sumCredits(@Param("studentId") Integer studentId, @Param("semesterId") Integer semesterId);

    List<Enrollment> findByCourseSectionIdOrderByIdAsc(Integer courseSectionId);

    /** One page of a section's enrollments (every status), by student name. */
    @Query(value = """
            select e from Enrollment e
            join fetch e.student st
            join fetch st.user u
            where e.courseSection.id = :sectionId
            order by u.lastName, u.firstName, e.id
            """, countQuery = "select count(e) from Enrollment e where e.courseSection.id = :sectionId")
    Page<Enrollment> findPageBySection(@Param("sectionId") Integer sectionId, Pageable pageable);

    @Query("""
            select e from Enrollment e join fetch e.student st join fetch st.user
            where e.courseSection.id = :sectionId
            """)
    List<Enrollment> findWithStudentsBySectionId(@Param("sectionId") Integer sectionId);

    /** Enrollments with submitted grades, with what the study plan needs of their sections. */
    @Query("""
            select e from Enrollment e join fetch e.courseSection s join fetch s.course join fetch s.semester
            where e.student.id in :studentIds and s.gradesSubmittedAt is not null
            """)
    List<Enrollment> findGradedByStudents(@Param("studentIds") Collection<Integer> studentIds);

    List<Enrollment> findByStudentIdIn(Collection<Integer> studentIds);

    /**
     * Active enrollments e (of student st, in section cs of course c and semester s) where the student tried a
     * prerequisite but does not meet it now (see EnrollmentRules.meets), and staff have not let them stay. Those who
     * never tried it are left out: adding a prerequisite says nothing about the students already in the course.
     */
    String FAILED_PREREQUISITE = """
            where e.status = 'ACTIVE' and e.prerequisitesWaived = false
              and cs.gradesSubmittedAt is null and (cs.status is null or cs.status <> 'CANCELLED')
              and exists (select 1 from Course pc join pc.prerequisites p
                          where pc = c
                            and exists (select 1 from Enrollment x where x.student = st and x.courseSection.course = p)
                            and not exists (select 1 from Enrollment x
                                where x.student = st and x.courseSection.course = p
                                  and ((x.status <> 'DROPPED' and x.finalGrade is not null
                                        and x.letterGrade <> 'F' and x.courseSection.gradesSubmittedAt is not null)
                                    or (x.status = 'ACTIVE' and x.courseSection.gradesSubmittedAt is null
                                        and (x.courseSection.status is null or x.courseSection.status <> 'CANCELLED')
                                        and x.courseSection.semester.startDate < s.startDate))))
            """;

    @Query(value = """
            select e from Enrollment e join fetch e.student st join fetch st.user u
            join fetch e.courseSection cs join fetch cs.course c join fetch cs.semester s
            """ + FAILED_PREREQUISITE + " order by c.courseCode, s.startDate, cs.sectionCode, u.lastName, u.firstName, e.id",
            countQuery = """
            select count(e) from Enrollment e join e.student st join e.courseSection cs join cs.course c join cs.semester s
            """ + FAILED_PREREQUISITE)
    Page<Enrollment> findFailedPrerequisites(Pageable pageable);

    /** Of those, the enrollments of these students in courses that require this one. */
    @Query("""
            select e from Enrollment e join fetch e.student st
            join fetch e.courseSection cs join fetch cs.course c join fetch cs.semester s
            """ + FAILED_PREREQUISITE + """
             and st.id in :studentIds
             and exists (select 1 from Course rc join rc.prerequisites rp where rc = c and rp.id = :requiredId)
            """)
    List<Enrollment> findFailedPrerequisite(@Param("requiredId") Integer requiredId, @Param("studentIds") Collection<Integer> studentIds);

    @Query("""
            select count(e) from Enrollment e join e.student st join e.courseSection cs join cs.course c join cs.semester s
            """ + FAILED_PREREQUISITE)
    long countFailedPrerequisites();
}
