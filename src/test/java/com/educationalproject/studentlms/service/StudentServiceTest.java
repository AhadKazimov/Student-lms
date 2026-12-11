package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.RegisterStudentRequest;
import com.educationalproject.studentlms.dto.StudentResponse;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.SpecializationRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentServiceTest {

    @Mock UserRepository userRepository;
    @Mock StudentRepository studentRepository;
    @Mock SpecializationRepository specializationRepository;

    /** Real BCrypt (low cost for speed), so the test proves the stored hash matches the password. */
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private StudentService service;

    @BeforeEach
    void setUp() {
        service = new StudentService(userRepository, studentRepository, specializationRepository, passwordEncoder);

        Specialization se = new Specialization();
        se.setId(1);
        se.setName("Software Engineering");
        lenient().when(specializationRepository.findById(1)).thenReturn(Optional.of(se));
        lenient().when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(50);
            return u;
        });
        lenient().when(studentRepository.save(any(Student.class))).thenAnswer(inv -> {
            Student s = inv.getArgument(0);
            s.setId(30);
            return s;
        });
    }

    @Test
    void registersStudentWithUserAccount() {
        StudentResponse r = service.registerStudent(request());

        assertThat(r.getStudentId()).isEqualTo(30);
        assertThat(r.getFirstName()).isEqualTo("Leyla");
        assertThat(r.getLastName()).isEqualTo("Aliyeva");
        assertThat(r.getEmail()).isEqualTo("leyla@uni.edu");
        assertThat(r.getSpecializationName()).isEqualTo("Software Engineering");
        assertThat(r.getAdmissionYear()).isEqualTo(2026);
    }

    @Test
    void newAccountIsAStudentNeverAnotherRole() {
        service.registerStudent(request());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getRole()).isEqualTo(User.Role.STUDENT);
        assertThat(captor.getValue().getUniversityNumber()).isEqualTo("2026-0042");
    }

    @Test
    void passwordIsStoredHashedNotPlain() {
        service.registerStudent(request());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        String hash = captor.getValue().getPasswordHash();
        assertThat(hash).isNotEqualTo("S3cure-pass").startsWith("$2");
        assertThat(passwordEncoder.matches("S3cure-pass", hash)).isTrue();
    }

    @Test
    void studentProfileStartsInYearOneAndActive() {
        service.registerStudent(request());

        ArgumentCaptor<Student> captor = ArgumentCaptor.forClass(Student.class);
        verify(studentRepository).save(captor.capture());
        Student saved = captor.getValue();
        assertThat(saved.getYearLevel()).isEqualTo(1);
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        assertThat(saved.getAdmissionYear()).isEqualTo(2026);
        assertThat(saved.getUser().getId()).isEqualTo(50);
        assertThat(saved.getSpecialization().getName()).isEqualTo("Software Engineering");
    }

    @Test
    void unknownSpecializationIsRejectedBeforeAnythingIsSaved() {
        when(specializationRepository.findById(9)).thenReturn(Optional.empty());
        RegisterStudentRequest r = request();
        r.setSpecializationId(9);

        assertThatThrownBy(() -> service.registerStudent(r))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Specialization not found");
        verify(userRepository, never()).save(any());
        verify(studentRepository, never()).save(any());
    }

    private static RegisterStudentRequest request() {
        RegisterStudentRequest r = new RegisterStudentRequest();
        r.setFirstName("Leyla");
        r.setLastName("Aliyeva");
        r.setEmail("leyla@uni.edu");
        r.setPassword("S3cure-pass");
        r.setUniversityNumber("2026-0042");
        r.setSpecializationId(1);
        r.setAdmissionYear(2026);
        return r;
    }
}
