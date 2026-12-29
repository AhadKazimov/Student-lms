package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ChangeRoleRequest;
import com.educationalproject.studentlms.dto.UserAccountResponse;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.DepartmentRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.ExamRetakeRepository;
import com.educationalproject.studentlms.repository.SpecializationRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.RequestParsing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.Optional;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

/**
 * The admin moves an account between student, teacher, registrar and admin.
 *
 * <ul>
 *   <li>Nothing is deleted. A student keeps their student record (grades, transcript) and a teacher keeps their
 *       teacher record (sections taught, ratings); moving the account back picks the same record up again.</li>
 *   <li>The account must first be free of unfinished work: a student enrolled in a section whose grades are not
 *       submitted, or a teacher assigned to one, is refused, so no course is left without its student or teacher.</li>
 *   <li>Admins cannot change their own role, so there is always an admin left to undo a mistake.</li>
 *   <li>Every session of the account ends, so its menu and rights change at the next login.</li>
 * </ul>
 */
@Service
public class RoleChangeService {

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final ExamRetakeRepository examRetakeRepository;
    private final TeacherCourseSectionRepository teacherSectionRepository;
    private final SpecializationRepository specializationRepository;
    private final DepartmentRepository departmentRepository;
    private final AccountService accountService;
    private final AuditService audit;

    public RoleChangeService(UserRepository userRepository, StudentRepository studentRepository,
                             TeacherRepository teacherRepository, EnrollmentRepository enrollmentRepository,
                             TeacherCourseSectionRepository teacherSectionRepository,
                             SpecializationRepository specializationRepository,
                             DepartmentRepository departmentRepository, AccountService accountService,
                             AuditService audit, ExamRetakeRepository examRetakeRepository) {
        this.examRetakeRepository = examRetakeRepository;
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.teacherSectionRepository = teacherSectionRepository;
        this.specializationRepository = specializationRepository;
        this.departmentRepository = departmentRepository;
        this.accountService = accountService;
        this.audit = audit;
    }

    @Transactional
    public UserAccountResponse changeRole(String adminEmail, Integer userId, ChangeRoleRequest request) {
        InputValidation.requireValue(request, "request");
        User.Role wanted = RequestParsing.parseEnum(User.Role.class, request.getRole(), "role");
        InputValidation.requireValue(userId, "userId");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        User.Role current = user.getRole();
        if (user.getEmail().equalsIgnoreCase(adminEmail)) {
            throw new IllegalStateException("You cannot change your own role");
        }
        if (wanted == current) {
            throw new IllegalArgumentException(name(user) + " is already " + article(wanted));
        }

        checkNothingUnfinished(user, current);

        Integer profileId = switch (wanted) {
            case STUDENT -> studentProfile(user, request).getId();
            case TEACHER -> teacherProfile(user, request).getId();
            case ADMIN, REGISTRAR -> null;
        };

        user.setRole(wanted);
        accountService.endSessions(user);
        user = userRepository.save(user);
        audit.record(event("ROLE_CHANGED", "user", user.getId()).subject(user)
                .before(values("role", current.name()))
                .after(profileId == null ? values("role", wanted.name())
                        : values("role", wanted.name(), wanted == User.Role.STUDENT ? "studentId" : "teacherId", profileId)));
        return AccountService.toResponse(user);
    }

    /** A student still in a course, or a teacher still teaching one, keeps that role until the course is done. */
    private void checkNothingUnfinished(User user, User.Role current) {
        if (current == User.Role.STUDENT) {
            Optional<Student> student = studentRepository.findByUserId(user.getId());
            long open = student.map(s -> enrollmentRepository.countUnfinishedByStudentId(s.getId())).orElse(0L);
            if (open > 0) {
                throw new IllegalStateException(name(user) + " is enrolled in " + count(open, "section")
                        + " whose grades are not submitted yet. Drop them from those sections first,"
                        + " or wait until the grades are submitted.");
            }
            student.ifPresent(s -> ExamRetakeService.requireNoneWaiting(examRetakeRepository, s));
        } else if (current == User.Role.TEACHER) {
            Optional<Teacher> teacher = teacherRepository.findByUserId(user.getId());
            long open = teacher.map(t -> teacherSectionRepository.countUnfinishedByTeacherId(t.getId())).orElse(0L);
            if (open > 0) {
                throw new IllegalStateException(name(user) + " teaches " + count(open, "section")
                        + " whose grades are not submitted yet. Assign another teacher to those sections first,"
                        + " or wait until the grades are submitted.");
            }
        }
    }

    private Student studentProfile(User user, ChangeRoleRequest request) {
        Optional<Student> existing = studentRepository.findByUserId(user.getId());
        if (existing.isPresent()) {
            return existing.get();
        }
        InputValidation.requireValue(request.getSpecializationId(), "specializationId");
        Integer admissionYear = InputValidation.requireValue(request.getAdmissionYear(), "admissionYear");
        int nextYear = Year.now().getValue() + 1;
        if (admissionYear < 1950 || admissionYear > nextYear) {
            throw new IllegalArgumentException("admissionYear must be between 1950 and " + nextYear);
        }
        if (user.getUniversityNumber() == null || user.getUniversityNumber().isBlank()) {
            String number = InputValidation.requireText(request.getUniversityNumber(), "universityNumber", 50);
            if (userRepository.existsByUniversityNumber(number)) {
                throw new IllegalStateException("An account with this university number already exists");
            }
            user.setUniversityNumber(number);
        }
        Specialization specialization = specializationRepository.findById(request.getSpecializationId())
                .orElseThrow(() -> new IllegalArgumentException("Specialization not found: " + request.getSpecializationId()));

        Student student = new Student();
        student.setUser(user);
        student.setSpecialization(specialization);
        student.setAdmissionYear(admissionYear);
        student.setStatus("ACTIVE");
        return studentRepository.save(student);
    }

    private Teacher teacherProfile(User user, ChangeRoleRequest request) {
        Optional<Teacher> existing = teacherRepository.findByUserId(user.getId());
        if (existing.isPresent()) {
            return existing.get();
        }
        InputValidation.requireValue(request.getDepartmentId(), "departmentId");
        Department department = departmentRepository.findById(request.getDepartmentId())
                .orElseThrow(() -> new IllegalArgumentException("Department not found: " + request.getDepartmentId()));

        Teacher teacher = new Teacher();
        teacher.setUser(user);
        teacher.setDepartment(department);
        teacher.setAcademicTitle(InputValidation.optionalText(request.getAcademicTitle(), "academicTitle", 100));
        teacher.setOfficeNumber(InputValidation.optionalText(request.getOfficeNumber(), "officeNumber", 50));
        return teacherRepository.save(teacher);
    }

    private static String name(User user) {
        return user.getFirstName() + " " + user.getLastName();
    }

    private static String article(User.Role role) {
        return role == User.Role.ADMIN ? "an admin" : "a " + role.name().toLowerCase();
    }

    private static String count(long n, String noun) {
        return n == 1 ? "1 " + noun : n + " " + noun + "s";
    }
}
