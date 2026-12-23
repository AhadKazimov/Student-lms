package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AttendanceRecordResponse;
import com.educationalproject.studentlms.dto.SectionAttendanceResponse;
import com.educationalproject.studentlms.dto.TeacherRef;
import com.educationalproject.studentlms.dto.TimetableEntryResponse;
import com.educationalproject.studentlms.entity.Attendance;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AttendanceRepository;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Read-only views for students: their weekly timetable and their attendance record. */
@Service
public class StudentTimetableService {

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final ClassScheduleRepository classScheduleRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final AttendanceRepository attendanceRepository;
    private final AttendanceWarning warning;

    public StudentTimetableService(UserRepository userRepository,
                                   StudentRepository studentRepository,
                                   EnrollmentRepository enrollmentRepository,
                                   ClassScheduleRepository classScheduleRepository,
                                   TeacherCourseSectionRepository teacherCourseSectionRepository,
                                   AttendanceRepository attendanceRepository,
                                   AttendanceWarning warning) {
        this.warning = warning;
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.classScheduleRepository = classScheduleRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.attendanceRepository = attendanceRepository;
    }

    /**
     * Weekly classes of the sections the student is actively enrolled in, Monday to Sunday, earliest first.
     * With a semesterId, only that semester.
     */
    @Transactional(readOnly = true)
    public List<TimetableEntryResponse> getWeeklySchedule(String studentEmail, Integer semesterId) {
        Student student = currentStudent(studentEmail);
        List<ClassSchedule> classes = classScheduleRepository.findWeeklyScheduleForStudent(student.getId(), semesterId);
        if (classes.isEmpty()) {
            return List.of();
        }

        List<Integer> sectionIds = classes.stream().map(c -> c.getCourseSection().getId()).distinct().toList();
        Map<Integer, List<TeacherRef>> teachers = teacherCourseSectionRepository.findWithTeachersBySectionIds(sectionIds)
                .stream()
                .collect(Collectors.groupingBy(tcs -> tcs.getCourseSection().getId(), LinkedHashMap::new,
                        Collectors.mapping(StudentCourseService::teacherRef, Collectors.toList())));

        return classes.stream()
                .sorted(Comparator.comparing((ClassSchedule c) -> dayOrder(c.getDayOfWeek()))
                        .thenComparing(ClassSchedule::getStartTime)
                        .thenComparing(c -> c.getCourseSection().getCourse().getCourseCode()))
                .map(c -> toEntry(c, teachers.getOrDefault(c.getCourseSection().getId(), List.of())))
                .toList();
    }

    /**
     * Attendance for each section the student is or was enrolled in, with counts and rate.
     * With a courseSectionId, only that section; the student must be enrolled in it.
     */
    @Transactional(readOnly = true)
    public List<SectionAttendanceResponse> getAttendance(String studentEmail, Integer courseSectionId) {
        Student student = currentStudent(studentEmail);

        List<Enrollment> enrollments;
        if (courseSectionId != null) {
            Enrollment e = enrollmentRepository.findByStudentIdAndCourseSectionId(student.getId(), courseSectionId)
                    .orElseThrow(() -> new SecurityException("You are not enrolled in this course section"));
            enrollments = List.of(e);
        } else {
            enrollments = enrollmentRepository.findByStudentId(student.getId());
        }
        if (enrollments.isEmpty()) {
            return List.of();
        }

        Map<Integer, List<Attendance>> byEnrollment = attendanceRepository
                .findWithScheduleByEnrollmentIds(enrollments.stream().map(Enrollment::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(a -> a.getEnrollment().getId()));

        return enrollments.stream()
                .sorted(Comparator.comparing((Enrollment e) -> e.getCourseSection().getCourse().getCourseCode())
                        .thenComparing(e -> e.getCourseSection().getSectionCode()))
                .map(e -> {
                    SectionAttendanceResponse r = toSummary(e, byEnrollment.getOrDefault(e.getId(), List.of()));
                    r.setOverAbsenceLimit(warning.over(r.getAbsent(), r.getTotal()));
                    r.setWarnPercent(warning.percent());
                    return r;
                })
                .toList();
    }

    // ---------- helpers ----------

    private Student currentStudent(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        return studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));
    }

    private static int dayOrder(String day) {
        try {
            return DayOfWeek.valueOf(day).getValue();
        } catch (IllegalArgumentException | NullPointerException e) {
            return 8; // unknown values (only possible in old data) go last
        }
    }


    private static TimetableEntryResponse toEntry(ClassSchedule c, List<TeacherRef> teachers) {
        CourseSection sec = c.getCourseSection();
        TimetableEntryResponse r = new TimetableEntryResponse();
        r.setScheduleId(c.getId());
        r.setDayOfWeek(c.getDayOfWeek());
        r.setStartTime(c.getStartTime());
        r.setEndTime(c.getEndTime());
        r.setCourseSectionId(sec.getId());
        r.setCourseCode(sec.getCourse().getCourseCode());
        r.setCourseName(sec.getCourse().getCourseName());
        r.setSectionCode(sec.getSectionCode());
        r.setSemester(sec.getSemester().getName());
        r.setSemesterStart(sec.getSemester().getStartDate());
        r.setSemesterEnd(sec.getSemester().getEndDate());
        r.setBuilding(c.getClassroom().getBuilding().getName());
        r.setRoomNumber(c.getClassroom().getRoomNumber());
        r.setTeachers(teachers);
        return r;
    }

    private static SectionAttendanceResponse toSummary(Enrollment e, List<Attendance> records) {
        CourseSection sec = e.getCourseSection();
        SectionAttendanceResponse r = new SectionAttendanceResponse();
        r.setCourseSectionId(sec.getId());
        r.setCourseCode(sec.getCourse().getCourseCode());
        r.setCourseName(sec.getCourse().getCourseName());
        r.setSectionCode(sec.getSectionCode());

        List<AttendanceRecordResponse> list = new ArrayList<>();
        for (Attendance a : records) {
            switch (a.getStatus()) {
                case PRESENT -> r.setPresent(r.getPresent() + 1);
                case LATE -> r.setLate(r.getLate() + 1);
                case EXCUSED -> r.setExcused(r.getExcused() + 1);
                case ABSENT -> r.setAbsent(r.getAbsent() + 1);
            }
            AttendanceRecordResponse rec = new AttendanceRecordResponse();
            rec.setDate(a.getDate());
            rec.setDayOfWeek(a.getDate().getDayOfWeek().name());
            rec.setStartTime(a.getSchedule().getStartTime());
            rec.setEndTime(a.getSchedule().getEndTime());
            rec.setStatus(a.getStatus().name());
            rec.setNote(a.getNote());
            list.add(rec);
        }
        r.setRecords(list);
        r.setTotal(records.size());
        if (!records.isEmpty()) {
            r.setAttendanceRate(BigDecimal.valueOf(100L * (r.getPresent() + r.getLate()))
                    .divide(BigDecimal.valueOf(records.size()), 1, RoundingMode.HALF_UP));
        }
        return r;
    }
}
