package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.dto.RegisterTeacherRequest;
import com.educationalproject.studentlms.dto.TeacherResponse;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.DepartmentRepository;
import com.educationalproject.studentlms.repository.SpecializationRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

@Service
public class TeacherService {

    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final DepartmentRepository departmentRepository;
    private final SpecializationRepository specializationRepository;
    private final AccountService accountService;

    private final AuditService audit;

    public TeacherService(UserRepository userRepository,
                          TeacherRepository teacherRepository,
                          DepartmentRepository departmentRepository,
                          SpecializationRepository specializationRepository,
                          AccountService accountService,
                          AuditService audit) {
        this.audit = audit;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.departmentRepository = departmentRepository;
        this.specializationRepository = specializationRepository;
        this.accountService = accountService;
    }

    @Transactional
    public TeacherResponse registerTeacher(RegisterTeacherRequest request) {
        Teacher teacher = createTeacher(request);
        User user = teacher.getUser();
        TeacherResponse response = new TeacherResponse();
        response.setTeacherId(teacher.getId());
        response.setFirstName(user.getFirstName());
        response.setLastName(user.getLastName());
        response.setEmail(user.getEmail());
        response.setDepartmentName(teacher.getDepartment().getName());
        response.setSpecializationName(teacher.getSpecialization() != null ? teacher.getSpecialization().getName() : null);
        response.setAcademicTitle(teacher.getAcademicTitle());
        response.setOfficeNumber(teacher.getOfficeNumber());
        // The account starts with a one-time code instead of a password: shown once, here.
        var code = accountService.issueCode(user, null, Boolean.TRUE.equals(request.getEmailCode()));
        response.setOneTimeCode(code.code());
        response.setCodeExpiresAt(code.expiresAt());
        response.setCodeEmailed(code.emailed());
        return response;
    }

    /** Checks and saves a new teacher, without a login code yet (the caller issues it); also used by the CSV import. */
    @Transactional
    public Teacher createTeacher(RegisterTeacherRequest request) {
        String firstName = InputValidation.requireText(request.getFirstName(), "firstName", 50);
        String lastName = InputValidation.requireText(request.getLastName(), "lastName", 50);
        String email = InputValidation.requireEmail(request.getEmail());
        InputValidation.requireValue(request.getDepartmentId(), "departmentId");

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("An account with this email already exists");
        }

        Department department = departmentRepository.findById(request.getDepartmentId())
                .orElseThrow(() -> new IllegalArgumentException("Department not found: " + request.getDepartmentId()));

        Specialization specialization = null;
        if (request.getSpecializationId() != null) {
            specialization = specializationRepository.findById(request.getSpecializationId())
                    .orElseThrow(() -> new IllegalArgumentException("Specialization not found: " + request.getSpecializationId()));
        }

        User user = new User();
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPasswordHash("!"); // replaced by issueCode below: the account starts with a one-time code
        user.setRole(User.Role.TEACHER);
        user = userRepository.save(user);

        Teacher teacher = new Teacher();
        teacher.setUser(user);
        teacher.setDepartment(department);
        teacher.setSpecialization(specialization);
        teacher.setAcademicTitle(InputValidation.optionalText(request.getAcademicTitle(), "academicTitle", 100));
        teacher.setOfficeNumber(InputValidation.optionalText(request.getOfficeNumber(), "officeNumber", 50));
        teacher = teacherRepository.save(teacher);
        audit.record(event("ACCOUNT_CREATED", "user", user.getId()).subject(user)
                .after(values("role", "TEACHER", "email", user.getEmail(), "teacherId", teacher.getId())));
        return teacher;
    }
}