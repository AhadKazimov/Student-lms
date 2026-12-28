package com.educationalproject.studentlms.service;

import org.springframework.transaction.annotation.Isolation;
import com.educationalproject.studentlms.dto.EnrollRequest;
import com.educationalproject.studentlms.dto.EnrollmentResponse;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.entity.*;
import com.educationalproject.studentlms.repository.*;
import com.educationalproject.studentlms.util.EnrollmentLimitException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class StudentEnrollmentService {

    private static final String SECTION_OPEN = "ACTIVE";
    private static final String ENROLLMENT_ACTIVE = "ACTIVE";

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final MaterialRepository materialRepository;
    private final ClassScheduleRepository classScheduleRepository;
    private final DropDeadline dropDeadline;
    private final AuditService audit;
    private final DropNotice dropNotice;
    private final WaitlistService waitlist;
    private final StoredFileService storedFiles;

    public StudentEnrollmentService(UserRepository userRepository,
                                    StudentRepository studentRepository,
                                    CourseSectionRepository courseSectionRepository,
                                    EnrollmentRepository enrollmentRepository,
                                    MaterialRepository materialRepository,
                                    ClassScheduleRepository classScheduleRepository,
                                    DropDeadline dropDeadline,
                                    AuditService audit,
                                    DropNotice dropNotice,
                                    WaitlistService waitlist,
                                    StoredFileService storedFiles) {
        this.storedFiles = storedFiles;
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.materialRepository = materialRepository;
        this.classScheduleRepository = classScheduleRepository;
        this.dropDeadline = dropDeadline;
        this.audit = audit;
        this.dropNotice = dropNotice;
        this.waitlist = waitlist;
    }

    /**
     * The student takes themselves out of a section, until the drop deadline (see DropDeadline) and while its grades
     * are open. Like an admin's drop: grades, submissions and attendance are kept, and the audit log records it.
     * Joining again goes through an admin (reinstate).
     */
    // READ COMMITTED: once the section is locked, its seats and waitlist must be read as others left them.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void drop(String studentEmail, Integer courseSectionId) {
        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));
        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));
        if (courseSectionId == null) {
            throw new IllegalArgumentException("courseSectionId is required");
        }
        Enrollment e = enrollmentRepository.findByStudentIdAndCourseSectionId(student.getId(), courseSectionId)
                .orElseThrow(() -> new SecurityException("You are not enrolled in this course section"));
        if (!ENROLLMENT_ACTIVE.equals(e.getStatus())) {
            throw new IllegalStateException("Only an ACTIVE enrollment can be dropped; this one is " + e.getStatus());
        }
        CourseSection section = e.getCourseSection();
        section.requireGradesOpen();
        if (dropDeadline.passed(section.getSemester())) {
            throw new IllegalStateException("The last day to drop this course was "
                    + dropDeadline.lastDay(section.getSemester()) + ". Ask an admin to take you out of it.");
        }
        e.setStatus("DROPPED");
        enrollmentRepository.save(e);
        audit.record(AuditService.event("ENROLLMENT_DROPPED", "enrollment", e.getId()).section(section.getId())
                .student(student)
                .before(AuditService.values("status", "ACTIVE")).after(AuditService.values("status", "DROPPED")));
        dropNotice.studentLeft(e, true);
        waitlist.fillFreeSeats(section.getId());
    }

    // READ COMMITTED: once the section lock is granted, the count must see what others committed meanwhile.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public EnrollmentResponse enroll(String studentEmail, EnrollRequest request) {
        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));

        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));

        if (request.getCourseSectionId() == null) {
            throw new IllegalArgumentException("courseSectionId is required");
        }
        return toResponse(join(student, request.getCourseSectionId(), false, false));
    }

    /**
     * An admin or registrar puts a student into a section. The same rules as when students enroll themselves: the
     * section is open and has a free seat, and it fits the student's other sections. The credit limit, prerequisites
     * and the rule against repeating a passed course are a warning here: anyway enrolls regardless. Recorded in the audit log.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public EnrollmentResponse enrollByStaff(Integer studentId, Integer courseSectionId, boolean anyway) {
        if (studentId == null) {
            throw new IllegalArgumentException("studentId is required");
        }
        Student student = studentRepository.findById(studentId)
                // A student record stays when its account moves to another role.
                .filter(s -> s.getUser().getRole() == User.Role.STUDENT)
                .orElseThrow(() -> new IllegalArgumentException("Student not found: " + studentId));
        if (Boolean.FALSE.equals(student.getUser().getIsActive())) {
            throw new IllegalStateException("This account is deactivated");
        }
        enrollmentRepository.findByStudentIdAndCourseSectionId(studentId, courseSectionId)
                .filter(e -> "DROPPED".equals(e.getStatus()))
                .ifPresent(e -> {
                    throw new IllegalStateException(
                            "This student was in this section before: reinstate them in its enrollment list instead");
                });
        Enrollment enrollment = join(student, courseSectionId, true, anyway);
        audit.record(AuditService.event("ENROLLED_BY_STAFF", "enrollment", enrollment.getId()).section(courseSectionId)
                .student(student).after(AuditService.values("status", ENROLLMENT_ACTIVE)));
        return toResponse(enrollment);
    }

    /** Checks every rule and enrolls. Call in a READ COMMITTED transaction (see countByCourseSectionIdAndStatus). */
    private Enrollment join(Student student, Integer courseSectionId, boolean byStaff, boolean anyway) {
        CourseSection courseSection = courseSectionRepository.findByIdForUpdate(courseSectionId)
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + courseSectionId));

        if (!SECTION_OPEN.equalsIgnoreCase(courseSection.getStatus())) {
            throw new IllegalStateException("This course section is not open for enrollment");
        }
        courseSection.requireGradesOpen();
        studentRepository.findByIdForUpdate(student.getId());
        EnrollmentRules.requireActive(studentRepository, student);
        if (enrollmentRepository.existsByStudentIdAndCourseSectionId(student.getId(), courseSection.getId())) {
            throw new IllegalStateException("Already enrolled in this course section");
        }
        EnrollmentRules.requireFits(enrollmentRepository, classScheduleRepository, student, courseSection);
        Integer capacity = courseSection.getCapacity();
        if (capacity != null
                && enrollmentRepository.countByCourseSectionIdAndStatus(courseSection.getId(), ENROLLMENT_ACTIVE) >= capacity) {
            throw new IllegalStateException("This course section is full");
        }
        String problem = anyway ? null : EnrollmentRules.limitProblem(enrollmentRepository, student, courseSection);
        if (problem != null) {
            throw byStaff ? new EnrollmentLimitException(problem) : new IllegalStateException(problem);
        }

        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setCourseSection(courseSection);
        enrollment.setEnrollmentDate(LocalDate.now());
        enrollment.setStatus(ENROLLMENT_ACTIVE);
        // Staff saw the warning and went ahead: that settles it (see PrerequisiteService.failed).
        enrollment.setPrerequisitesWaived(anyway
                && !EnrollmentRules.missingPrerequisites(enrollmentRepository, student, courseSection).isEmpty());
        enrollment = enrollmentRepository.save(enrollment);
        waitlist.forget(student.getId(), courseSection.getId());
        return enrollment;
    }

    private static EnrollmentResponse toResponse(Enrollment enrollment) {
        CourseSection courseSection = enrollment.getCourseSection();
        EnrollmentResponse response = new EnrollmentResponse();
        response.setEnrollmentId(enrollment.getId());
        response.setCourseCode(courseSection.getCourse().getCourseCode());
        response.setCourseName(courseSection.getCourse().getCourseName());
        response.setSectionCode(courseSection.getSectionCode());
        response.setStatus(enrollment.getStatus());
        return response;
    }

    public List<MaterialResponse> getMaterialsForSection(String studentEmail, Integer courseSectionId) {
        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));

        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));

        boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseSectionId(student.getId(), courseSectionId);
        if (!enrolled) {
            throw new SecurityException("You are not enrolled in this course section");
        }

        List<Material> materials = materialRepository.findByCourseSectionId(courseSectionId);
        var files = storedFiles.ofMaterials(materials.stream().map(Material::getId).toList());
        return materials.stream().map(m -> {
            MaterialResponse response = new MaterialResponse();
            response.setMaterialId(m.getId());
            response.setTitle(m.getTitle());
            response.setDescription(m.getDescription());
            response.setFileUrl(m.getFileUrl());
            response.setFiles(files.getOrDefault(m.getId(), List.of()));
            response.setMaterialType(m.getMaterialType());
            response.setCourseSectionCode(m.getCourseSection().getSectionCode());
            return response;
        }).toList();
    }
}