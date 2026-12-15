package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.MeResponse;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Who is logged in: for the app's header and to decide which screens to show. */
@Service
public class CurrentUserService {

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;

    public CurrentUserService(UserRepository userRepository, StudentRepository studentRepository,
                              TeacherRepository teacherRepository) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
    }

    @Transactional(readOnly = true)
    public MeResponse me(String email) {
        User u = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        Integer studentId = u.getRole() == User.Role.STUDENT
                ? studentRepository.findByUserId(u.getId()).map(s -> s.getId()).orElse(null) : null;
        Integer teacherId = u.getRole() == User.Role.TEACHER
                ? teacherRepository.findByUserId(u.getId()).map(t -> t.getId()).orElse(null) : null;
        return new MeResponse(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(),
                u.getRole() == null ? null : u.getRole().name(), studentId, teacherId, u.isMustChangePassword(),
                u.getLanguage());
    }
}
