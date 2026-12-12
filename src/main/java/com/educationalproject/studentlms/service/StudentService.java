package com.educationalproject.studentlms.service;

import java.time.Year;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.dto.RegisterStudentRequest;
import com.educationalproject.studentlms.dto.StudentResponse;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.SpecializationRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

@Service
public class StudentService {

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final SpecializationRepository specializationRepository;
    private final AccountService accountService;

    private final AuditService audit;

    public StudentService(UserRepository userRepository,
                          StudentRepository studentRepository,
                          SpecializationRepository specializationRepository,
                          AccountService accountService,
                          AuditService audit) {
        this.audit = audit;
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.specializationRepository = specializationRepository;
        this.accountService = accountService;
    }

    @Transactional
    public StudentResponse registerStudent(RegisterStudentRequest request) {
        Student student = createStudent(request);
        User user = student.getUser();
        StudentResponse response = new StudentResponse();
        response.setStudentId(student.getId());
        response.setFirstName(user.getFirstName());
        response.setLastName(user.getLastName());
        response.setEmail(user.getEmail());
        response.setSpecializationName(student.getSpecialization().getName());
        response.setAdmissionYear(student.getAdmissionYear());
        // The account starts with a one-time code instead of a password: shown once, here.
        var code = accountService.issueCode(user, null, Boolean.TRUE.equals(request.getEmailCode()));
        response.setOneTimeCode(code.code());
        response.setCodeExpiresAt(code.expiresAt());
        response.setCodeEmailed(code.emailed());
        return response;
    }

    /**
     * Checks and saves a new student, without a login code yet (the caller issues it): also used by the CSV
     * import, which checks every row first and issues all the codes at the end.
     */
    @Transactional
    public Student createStudent(RegisterStudentRequest request) {
        String firstName = InputValidation.requireText(request.getFirstName(), "firstName", 50);
        String lastName = InputValidation.requireText(request.getLastName(), "lastName", 50);
        String email = InputValidation.requireEmail(request.getEmail());
        String universityNumber = InputValidation.requireText(request.getUniversityNumber(), "universityNumber", 50);
        InputValidation.requireValue(request.getSpecializationId(), "specializationId");
        Integer admissionYear = InputValidation.requireValue(request.getAdmissionYear(), "admissionYear");
        int nextYear = Year.now().getValue() + 1;
        if (admissionYear < 1950 || admissionYear > nextYear) {
            throw new IllegalArgumentException("admissionYear must be between 1950 and " + nextYear);
        }

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("An account with this email already exists");
        }
        if (userRepository.existsByUniversityNumber(universityNumber)) {
            throw new IllegalStateException("An account with this university number already exists");
        }

        Specialization specialization = specializationRepository.findById(request.getSpecializationId())
                .orElseThrow(() -> new IllegalArgumentException("Specialization not found: " + request.getSpecializationId()));

        User user = new User();
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPasswordHash("!"); // replaced by issueCode below: the account starts with a one-time code
        user.setRole(User.Role.STUDENT);
        user.setUniversityNumber(universityNumber);
        user = userRepository.save(user);

        Student student = new Student();
        student.setUser(user);
        student.setSpecialization(specialization);
        student.setAdmissionYear(request.getAdmissionYear());
        student.setYearLevel(1);
        student.setStatus("ACTIVE");
        student = studentRepository.save(student);
        audit.record(event("ACCOUNT_CREATED", "user", user.getId()).subject(user)
                .after(values("role", "STUDENT", "email", user.getEmail(), "universityNumber", universityNumber,
                        "studentId", student.getId())));
        return student;
    }
}