package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Announcement;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.repository.AnnouncementRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.Versions;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Announcements to a whole section. Any teacher of the section posts, edits and deletes them; its students read them
 * and get one email when one is posted. An edit sends no email: fixing a typo should not reach 35 inboxes again.
 */
@Service
public class AnnouncementService {

    static final int MAX_TEXT = 5000;
    /** What the dashboard shows: at most this many, from the last days. */
    static final int RECENT = 5;
    static final int RECENT_DAYS = 14;

    public record NewAnnouncement(Integer courseSectionId, String title, String text) {
    }

    public record EditAnnouncement(String title, String text, Integer version) {
    }

    public record AnnouncementView(Integer announcementId, Integer courseSectionId, String courseCode, String sectionCode,
                                   String title, String text, String teacherName, LocalDateTime createdAt,
                                   LocalDateTime editedAt, Integer version) {
    }

    private final AnnouncementRepository announcements;
    private final CourseSectionRepository sections;
    private final EnrollmentRepository enrollments;
    private final UserRepository users;
    private final StudentRepository students;
    private final TeacherAccess teacherAccess;
    private final Notifications notifications;
    private final Clock clock;

    public AnnouncementService(AnnouncementRepository announcements, CourseSectionRepository sections,
                               EnrollmentRepository enrollments, UserRepository users, StudentRepository students,
                               TeacherAccess teacherAccess, Notifications notifications, Clock clock) {
        this.announcements = announcements;
        this.sections = sections;
        this.enrollments = enrollments;
        this.users = users;
        this.students = students;
        this.teacherAccess = teacherAccess;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public AnnouncementView post(String teacherEmail, NewAnnouncement request) {
        Integer sectionId = InputValidation.requireValue(request.courseSectionId(), "courseSectionId");
        Teacher teacher = teacherAccess.requireTeaches(teacherEmail, sectionId);
        CourseSection section = sections.findById(sectionId)
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + sectionId));
        Announcement a = new Announcement();
        a.setCourseSection(section);
        a.setTeacher(teacher);
        a.setTitle(InputValidation.requireText(request.title(), "title", 200));
        a.setBody(InputValidation.requireText(request.text(), "text", MAX_TEXT));
        a.setCreatedAt(now());
        announcements.save(a);
        if (notifications.on()) {
            notifications.sendToStudentsOf(sectionId, EmailKind.ANNOUNCEMENT,
                    "New announcement: " + a.getTitle() + " (" + section.getCourse().getCourseCode() + ")",
                    "Your teacher posted an announcement in " + GradeSubmissionService.courseName(section)
                            + ". Open the course to read it.",
                    "/courses/" + sectionId + "?tab=announcements");
        }
        return view(a);
    }

    @Transactional
    public AnnouncementView edit(String teacherEmail, Integer id, EditAnnouncement request) {
        Announcement a = findOwn(teacherEmail, id);
        Versions.check(a.getVersion(), request.version());
        String title = InputValidation.requireText(request.title(), "title", 200);
        String text = InputValidation.requireText(request.text(), "text", MAX_TEXT);
        if (!title.equals(a.getTitle()) || !text.equals(a.getBody())) {
            a.setTitle(title);
            a.setBody(text);
            a.setEditedAt(now());
            announcements.saveAndFlush(a); // so the answer carries the new version
        }
        return view(a);
    }

    @Transactional
    public void delete(String teacherEmail, Integer id) {
        announcements.delete(findOwn(teacherEmail, id));
    }

    @Transactional(readOnly = true)
    public List<AnnouncementView> forTeacher(String teacherEmail, Integer sectionId) {
        teacherAccess.requireTeaches(teacherEmail, sectionId);
        return announcements.findBySection(sectionId).stream().map(AnnouncementService::view).toList();
    }

    /** For anyone who is or was enrolled, like the section's materials. */
    @Transactional(readOnly = true)
    public List<AnnouncementView> forStudent(String studentEmail, Integer sectionId) {
        if (!enrollments.existsByStudentIdAndCourseSectionId(student(studentEmail).getId(), sectionId)) {
            throw new SecurityException("You are not enrolled in this course section");
        }
        return announcements.findBySection(sectionId).stream().map(AnnouncementService::view).toList();
    }

    /** The newest ones across the student's current courses, for their dashboard. */
    @Transactional(readOnly = true)
    public List<AnnouncementView> recentForStudent(String studentEmail) {
        return announcements.findRecentForStudent(student(studentEmail).getId(), now().minusDays(RECENT_DAYS), Limit.of(RECENT))
                .stream().map(AnnouncementService::view).toList();
    }

    private Student student(String email) {
        User user = users.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        return students.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));
    }

    private Announcement findOwn(String teacherEmail, Integer id) {
        Announcement a = announcements.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Announcement not found: " + id));
        teacherAccess.requireTeaches(teacherEmail, a.getCourseSection().getId());
        return a;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).withNano(0);
    }

    private static AnnouncementView view(Announcement a) {
        CourseSection s = a.getCourseSection();
        User by = a.getTeacher().getUser();
        return new AnnouncementView(a.getId(), s.getId(), s.getCourse().getCourseCode(), s.getSectionCode(), a.getTitle(),
                a.getBody(), by.getFirstName() + " " + by.getLastName(), a.getCreatedAt(), a.getEditedAt(), a.getVersion());
    }
}
