package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.RegisterTeacherRequest;
import com.educationalproject.studentlms.dto.TeacherResponse;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.DepartmentRepository;
import com.educationalproject.studentlms.repository.SpecializationRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.educationalproject.studentlms.dto.OneTimeCodeResponse;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Teacher accounts are created by an admin; they get the same input checks as student registration. */
@ExtendWith(MockitoExtension.class)
class TeacherServiceTest {

    final AuditService audit = org.mockito.Mockito.mock(AuditService.class);

    @Mock UserRepository userRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock DepartmentRepository departmentRepository;
    @Mock SpecializationRepository specializationRepository;

    private final AccountService accountService = org.mockito.Mockito.mock(AccountService.class);
    static final OneTimeCodeResponse CODE =
            new OneTimeCodeResponse(1, "x@uni.edu", "ABCD-EFGH-JKMN", java.time.LocalDateTime.of(2026, 12, 13, 10, 0));
    private TeacherService service;

    @BeforeEach
    void setUp() {
        service = new TeacherService(userRepository, teacherRepository, departmentRepository,
                specializationRepository, accountService, audit);
        org.mockito.Mockito.lenient().when(accountService.issueCode(any(User.class), org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(CODE);

        Department cs = new Department();
        cs.setId(1);
        cs.setName("Computer Engineering");
        lenient().when(departmentRepository.findById(1)).thenReturn(Optional.of(cs));
        lenient().when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(teacherRepository.save(any(Teacher.class))).thenAnswer(inv -> {
            Teacher t = inv.getArgument(0);
            t.setId(40);
            return t;
        });
    }

    @Test
    void registersTeacherWithAOneTimeCode() {
        when(accountService.issueCode(any(User.class), org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(CODE);
        TeacherResponse r = service.registerTeacher(request());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getRole()).isEqualTo(User.Role.TEACHER);
        assertThat(r.getOneTimeCode()).isEqualTo("ABCD-EFGH-JKMN");
        assertThat(r.getTeacherId()).isEqualTo(40);
        assertThat(r.getDepartmentName()).isEqualTo("Computer Engineering");
        assertThat(r.getSpecializationName()).isNull();
    }

    @Test
    void invalidEmailIsRejected() {
        RegisterTeacherRequest r = request();
        r.setEmail("not-an-email");

        assertThatThrownBy(() -> service.registerTeacher(r))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("email must be a valid email address");
        verify(userRepository, never()).save(any());
    }

    @Test
    void missingDepartmentIsRejected() {
        RegisterTeacherRequest r = request();
        r.setDepartmentId(null);

        assertThatThrownBy(() -> service.registerTeacher(r))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("departmentId is required");
    }

    @Test
    void duplicateEmailIsAConflict() {
        when(userRepository.existsByEmailIgnoreCase("nigar@uni.edu")).thenReturn(true);

        assertThatThrownBy(() -> service.registerTeacher(request()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("An account with this email already exists");
        verify(userRepository, never()).save(any());
    }

    private static RegisterTeacherRequest request() {
        RegisterTeacherRequest r = new RegisterTeacherRequest();
        r.setFirstName("Nigar");
        r.setLastName("Huseynova");
        r.setEmail("nigar@uni.edu");
        r.setDepartmentId(1);
        return r;
    }
}
