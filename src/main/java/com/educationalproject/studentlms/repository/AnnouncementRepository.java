package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Announcement;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AnnouncementRepository extends JpaRepository<Announcement, Integer> {

    /** A section's announcements, newest first. */
    @Query("""
            select a from Announcement a
            join fetch a.courseSection s join fetch s.course
            join fetch a.teacher t join fetch t.user
            where s.id = :sectionId
            order by a.createdAt desc, a.id desc
            """)
    List<Announcement> findBySection(@Param("sectionId") Integer sectionId);

    /** The newest announcements since a time, in the sections the student is active in. */
    @Query("""
            select a from Announcement a
            join fetch a.courseSection s join fetch s.course
            join fetch a.teacher t join fetch t.user
            where a.createdAt >= :since
              and exists (select e.id from Enrollment e
                          where e.courseSection = s and e.student.id = :studentId and e.status = 'ACTIVE')
            order by a.createdAt desc, a.id desc
            """)
    List<Announcement> findRecentForStudent(@Param("studentId") Integer studentId, @Param("since") LocalDateTime since,
                                            Limit limit);

    boolean existsByCourseSectionId(Integer courseSectionId);
}
