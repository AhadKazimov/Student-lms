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
import org.springframework.security.crypto.password.PasswordEncoder;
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
    private final PasswordEncoder passwordEncoder;

    private final AuditService audit;

    public TeacherService(UserRepository userRepository,
                          TeacherRepository teacherRepository,
                          DepartmentRepository departmentRepository,
                          SpecializationRepository specializationRepository,
                          PasswordEncoder passwordEncoder,
                          AuditService audit) {
        this.audit = audit;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.departmentRepository = departmentRepository;
        this.specializationRepository = specializationRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public TeacherResponse registerTeacher(RegisterTeacherRequest request) {
        String firstName = InputValidation.requireText(request.getFirstName(), "firstName", 50);
        String lastName = InputValidation.requireText(request.getLastName(), "lastName", 50);
        String email = InputValidation.requireEmail(request.getEmail());
        String password = InputValidation.requirePassword(request.getPassword());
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
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(User.Role.TEACHER);
        user = userRepository.save(user);

        Teacher teacher = new Teacher();
        teacher.setUser(user);
        teacher.setDepartment(department);
        teacher.setSpecialization(specialization);
        teacher.setAcademicTitle(request.getAcademicTitle());
        teacher.setOfficeNumber(request.getOfficeNumber());
        teacher = teacherRepository.save(teacher);
        audit.record(event("ACCOUNT_CREATED", "user", user.getId()).subject(user)
                .after(values("role", "TEACHER", "email", user.getEmail(), "teacherId", teacher.getId())));

        TeacherResponse response = new TeacherResponse();
        response.setTeacherId(teacher.getId());
        response.setFirstName(user.getFirstName());
        response.setLastName(user.getLastName());
        response.setEmail(user.getEmail());
        response.setDepartmentName(department.getName());
        response.setSpecializationName(specialization != null ? specialization.getName() : null);
        response.setAcademicTitle(teacher.getAcademicTitle());
        response.setOfficeNumber(teacher.getOfficeNumber());
        return response;
    }
}