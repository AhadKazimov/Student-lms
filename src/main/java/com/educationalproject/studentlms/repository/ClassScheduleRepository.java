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
}
