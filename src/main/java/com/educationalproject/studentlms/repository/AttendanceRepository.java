package com.educationalproject.studentlms.repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.educationalproject.studentlms.entity.Attendance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AttendanceRepository extends JpaRepository<Attendance, Integer> {
    List<Attendance> findByEnrollmentId(Integer enrollmentId);

    /** [enrollmentId, absences, marked classes] for the given enrollments; one with no marks is left out. */
    @Query("""
            select a.enrollment.id,
                   sum(case when a.status = com.educationalproject.studentlms.entity.Attendance.AttendanceStatus.ABSENT
                            then 1 else 0 end),
                   count(a)
            from Attendance a where a.enrollment.id in :enrollmentIds group by a.enrollment.id
            """)
    List<Object[]> countAbsences(@Param("enrollmentIds") Collection<Integer> enrollmentIds);

    /** Attendance for the given enrollments, newest first, with the class schedule loaded. */
    @Query("""
            select a from Attendance a
            join fetch a.schedule s
            where a.enrollment.id in :enrollmentIds
            order by a.date desc, s.startTime desc
            """)
    List<Attendance> findWithScheduleByEnrollmentIds(@Param("enrollmentIds") Collection<Integer> enrollmentIds);

    boolean existsByScheduleId(Integer scheduleId);

    Optional<Attendance> findByEnrollmentIdAndScheduleIdAndDate(Integer enrollmentId, Integer scheduleId, LocalDate date);

    @Query("select a from Attendance a join fetch a.enrollment where a.schedule.id = :scheduleId and a.date = :date")
    List<Attendance> findForClassMeeting(@Param("scheduleId") Integer scheduleId, @Param("date") LocalDate date);
}
