package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.WaitlistEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WaitlistRepository extends JpaRepository<WaitlistEntry, Integer> {

    /** The section's queue, first in line first. */
    @Query("""
            select w from WaitlistEntry w join fetch w.student s join fetch s.user
            where w.courseSection.id = :sectionId order by w.createdAt, w.id
            """)
    List<WaitlistEntry> queue(@Param("sectionId") Integer sectionId);

    Optional<WaitlistEntry> findByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);

    boolean existsByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);

    List<WaitlistEntry> findByStudentId(Integer studentId);

    /** [sectionId, how many wait] for the given sections. */
    @Query("""
            select w.courseSection.id, count(w) from WaitlistEntry w
            where w.courseSection.id in :sectionIds group by w.courseSection.id
            """)
    List<Object[]> countBySection(@Param("sectionIds") Collection<Integer> sectionIds);

    /** The place in the section's queue of the entry made at that time with that id, counting from 1. */
    @Query("""
            select count(w) from WaitlistEntry w where w.courseSection.id = :sectionId
              and (w.createdAt < :createdAt or (w.createdAt = :createdAt and w.id <= :id))
            """)
    long positionOf(@Param("sectionId") Integer sectionId, @Param("createdAt") java.time.LocalDateTime createdAt,
                    @Param("id") Integer id);
}
