package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Component;

/** Finds the logged-in teacher and checks that they teach a section. */
@Component
public class TeacherAccess {

    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;

    public TeacherAccess(UserRepository userRepository, TeacherRepository teacherRepository,
                         TeacherCourseSectionRepository teacherCourseSectionRepository) {
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
    }

    public Teacher currentTeacher(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        return teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));
    }

    /** The logged-in teacher, after checking they teach the section (403 otherwise). */
    public Teacher requireTeaches(String email, Integer courseSectionId) {
        Teacher teacher = currentTeacher(email);
        if (courseSectionId == null
                || !teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(teacher.getId(), courseSectionId)) {
            throw new SecurityException("You do not teach this course section");
        }
        return teacher;
    }
}
