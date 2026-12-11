package com.educationalproject.studentlms.service;

import java.time.Year;
import com.educationalproject.studentlms.util.AccountValidation;
import com.educationalproject.studentlms.dto.RegisterStudentRequest;
import com.educationalproject.studentlms.dto.StudentResponse;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.SpecializationRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentService {

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final SpecializationRepository specializationRepository;
    private final PasswordEncoder passwordEncoder;

    public StudentService(UserRepository userRepository,
                          StudentRepository studentRepository,
                          SpecializationRepository specializationRepository,
                          PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.specializationRepository = specializationRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public StudentResponse registerStudent(RegisterStudentRequest request) {
        String firstName = AccountValidation.requireText(request.getFirstName(), "firstName", 50);
        String lastName = AccountValidation.requireText(request.getLastName(), "lastName", 50);
        String email = AccountValidation.requireEmail(request.getEmail());
        String password = AccountValidation.requirePassword(request.getPassword());
        String universityNumber = AccountValidation.requireText(request.getUniversityNumber(), "universityNumber", 50);
        AccountValidation.requireValue(request.getSpecializationId(), "specializationId");
        Integer admissionYear = AccountValidation.requireValue(request.getAdmissionYear(), "admissionYear");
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
        user.setPasswordHash(passwordEncoder.encode(password));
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

        StudentResponse response = new StudentResponse();
        response.setStudentId(student.getId());
        response.setFirstName(user.getFirstName());
        response.setLastName(user.getLastName());
        response.setEmail(user.getEmail());
        response.setSpecializationName(specialization.getName());
        response.setAdmissionYear(student.getAdmissionYear());
        return response;
    }
}