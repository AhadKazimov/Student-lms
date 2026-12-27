package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AttendanceRequest;
import com.educationalproject.studentlms.dto.CreateAssessmentRequest;
import com.educationalproject.studentlms.dto.GradeSubmissionRequest;
import com.educationalproject.studentlms.dto.ReviewExamRequest;
import com.educationalproject.studentlms.dto.SendMessageRequest;
import com.educationalproject.studentlms.dto.StartConversationRequest;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Classroom;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.EmailOutbox;
import com.educationalproject.studentlms.entity.ExamSubmission;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.mail.DueSoonReminders;
import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.EmailSettingsService;
import com.educationalproject.studentlms.mail.EmailSettingsService.UpdateEmailSettings;
import com.educationalproject.studentlms.mail.MailGateway;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.mail.OutboxSender;
import com.educationalproject.studentlms.repository.EmailOutboxRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Email notifications with email turned on and a fake mail server, against the configured MySQL, in a transaction
 * that is rolled back. The background jobs are kept from running on their own (initial delay of a day); the tests
 * call them.
 */
@SpringBootTest(properties = {"app.mail.enabled=true", "app.mail.initial-delay-ms=86400000",
        "app.mail.base-url=https://lms.example.test"})
@Import(EmailDbTest.FakeMailConfig.class)
@Transactional
class EmailDbTest {

    /** Records what would have been sent; fails while `down` is set. */
    static class FakeMail implements MailGateway {
        final List<String[]> sent = new ArrayList<>();
        boolean down;

        @Override
        public void send(String to, String subject, String body) {
            if (down) {
                throw new IllegalStateException("Connection refused");
            }
            sent.add(new String[]{to, subject, body});
        }
    }

    @TestConfiguration
    static class FakeMailConfig {
        @Bean
        @Primary
        FakeMail fakeMail() {
            return new FakeMail();
        }
    }

    @Autowired FakeMail mail;
    @Autowired EntityManager em;
    @Autowired EmailOutboxRepository outbox;
    @Autowired Notifications notifications;
    @Autowired OutboxSender sender;
    @Autowired DueSoonReminders reminders;
    @Autowired EmailSettingsService settings;
    @Autowired GradeSubmissionService gradeSubmissions;
    @Autowired SubmissionService submissions;
    @Autowired AssessmentService assessments;
    @Autowired AttendanceService attendance;
    @Autowired ExamSubmissionService exams;
    @Autowired MessagingService messaging;
    @Autowired AccountService accounts;
    @Autowired StudentEnrollmentService studentEnrollments;
    @Autowired AdminAcademicService academic;
    @Autowired java.time.Clock clock;
    @Autowired WaitlistService waitlist;
    @Autowired AnnouncementService announcements;
    @Autowired StudentTimetableService timetable;
    @Autowired TeacherWorkspaceService workspace;

    DbFixture f;
    Teacher nigar;
    String teacherEmail;
    CourseSection a;
    Student ali;
    Student leyla;
    Student dropped;

    @BeforeEach
    void fixtures() {
        mail.sent.clear();
        mail.down = false;
        f = new DbFixture(em);
        nigar = f.teacher("Huseynova");
        teacherEmail = nigar.getUser().getEmail();
        a = f.section(f.course("CS"), "A");
        f.assign(nigar, a);
        ali = f.student("Aliyev");
        leyla = f.student("Mammadova");
        dropped = f.student("Gone");
        f.enroll(ali, a, "ACTIVE");
        f.enroll(leyla, a, "ACTIVE");
        f.enroll(dropped, a, "DROPPED");
        DbFixture.loginAs(nigar.getUser());
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private List<EmailOutbox> queuedFor(User u) {
        em.flush();
        return outbox.findAll().stream().filter(e -> u.getId().equals(e.getUserId())).toList();
    }

    private List<EmailOutbox> queuedFor(User u, EmailKind kind) {
        return queuedFor(u).stream().filter(e -> e.getKind().equals(kind.name())).toList();
    }

    private Set<String> ours() {
        return Set.of(ali.getUser().getEmail(), leyla.getUser().getEmail(), dropped.getUser().getEmail(), teacherEmail);
    }

    // ---------- what is queued ----------

    @Test
    void submittedGradesTellEveryActiveStudentWithoutTheGrade() {
        Assessment hw = f.assessment(a, "HW1", "100");
        Submission work = f.persist(new Submission(), s -> {
            s.setStudent(ali);
            s.setAssessment(hw);
            s.setTextAnswer("answer");
            s.setSubmittedAt(LocalDateTime.of(2026, 9, 19, 10, 0));
            s.setStatus("SUBMITTED");
        });
        // Refused while work is ungraded: nothing is queued.
        assertThatThrownBy(() -> gradeSubmissions.submit(teacherEmail, a.getId())).isInstanceOf(IllegalStateException.class);
        assertThat(queuedFor(ali.getUser())).isEmpty();

        GradeSubmissionRequest grade = new GradeSubmissionRequest();
        grade.setSubmissionId(work.getId());
        grade.setScore(new BigDecimal("7.25"));
        grade.setVersion(DbFixture.versionOf(em, Submission.class, work.getId()));
        submissions.grade(teacherEmail, grade);
        gradeSubmissions.submit(teacherEmail, a.getId());

        EmailOutbox toAli = queuedFor(ali.getUser(), EmailKind.GRADES_AVAILABLE).getFirst();
        assertThat(toAli.getToAddress()).isEqualTo(ali.getUser().getEmail());
        assertThat(toAli.getSubject()).isEqualTo("Final grades: " + a.getCourse().getCourseCode() + " Course CS, section A");
        assertThat(toAli.getBody()).startsWith("Hello Test,")
                .contains("https://lms.example.test/transcript")
                .contains("To turn it off: https://lms.example.test/account")
                .doesNotContain("7.25").doesNotContain("72.5");
        assertThat(queuedFor(leyla.getUser(), EmailKind.GRADES_AVAILABLE)).hasSize(1);
        assertThat(queuedFor(dropped.getUser())).as("a dropped student").isEmpty();
        assertThat(queuedFor(nigar.getUser())).as("teachers do not get students' emails").isEmpty();

        // Reopening tells the teacher, with the reason.
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));
        gradeSubmissions.reopen(a.getId(), "Ali's regrade request");
        assertThat(queuedFor(nigar.getUser(), EmailKind.GRADES_REOPENED)).singleElement()
                .satisfies(e -> assertThat(e.getBody()).contains("Ali's regrade request")
                        .contains("https://lms.example.test/sections/" + a.getId()));
    }

    @Test
    void aStudentLeavingTellsTheTeachersInTheirLanguage() {
        em.find(com.educationalproject.studentlms.entity.Semester.class, a.getSemester().getId())
                .setDropDeadline(java.time.LocalDate.now(clock));
        em.find(User.class, nigar.getUser().getId()).setLanguage("az");
        em.flush();
        String course = a.getCourse().getCourseCode() + " Course CS, section A";
        String inAz = a.getCourse().getCourseCode() + " Course CS (A qrupu)";
        User aliUser = ali.getUser();
        String aliName = aliUser.getFirstName() + " " + aliUser.getLastName()
                + (aliUser.getUniversityNumber() == null ? "" : " (" + aliUser.getUniversityNumber() + ")");

        DbFixture.loginAs(aliUser);
        studentEnrollments.drop(aliUser.getEmail(), a.getId());

        assertThat(queuedFor(nigar.getUser(), EmailKind.STUDENT_DROPPED)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("Tələbə qrupu tərk etdi: " + inAz);
            assertThat(e.getBody()).contains(aliName + " " + inAz + " kursundan çıxdı.")
                    .contains("https://lms.example.test/sections/" + a.getId());
        });
        assertThat(queuedFor(aliUser)).as("not the student").isEmpty();

        // Taken out by an admin: said so.
        em.find(User.class, nigar.getUser().getId()).setLanguage("en");
        em.flush();
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));
        Integer leylaEnrollment = em.createQuery("select e.id from Enrollment e where e.student.id = :s", Integer.class)
                .setParameter("s", leyla.getId()).getSingleResult();
        academic.dropEnrollment(leylaEnrollment);
        assertThat(queuedFor(nigar.getUser(), EmailKind.STUDENT_DROPPED)).hasSize(2)
                .anySatisfy(e -> assertThat(e.getBody()).contains(" was taken out of " + course + " by an administrator."));

        // Teachers can turn it off.
        assertThat(EmailKind.STUDENT_DROPPED.canTurnOff()).isTrue();
        assertThat(EmailKind.STUDENT_DROPPED.isFor(User.Role.STUDENT)).isFalse();
    }

    @Test
    void aSeatFromTheWaitlistIsEmailedInTheStudentsLanguage() {
        em.find(com.educationalproject.studentlms.entity.Semester.class, a.getSemester().getId())
                .setDropDeadline(java.time.LocalDate.now(clock));
        em.find(com.educationalproject.studentlms.entity.CourseSection.class, a.getId()).setCapacity(2);
        Student waiting = f.student("Waiting");
        em.find(User.class, waiting.getUser().getId()).setLanguage("ru");
        em.flush();
        waitlist.join(waiting.getUser().getEmail(), a.getId());

        DbFixture.loginAs(ali.getUser());
        studentEnrollments.drop(ali.getUser().getEmail(), a.getId());

        String course = a.getCourse().getCourseCode() + " Course CS (группа A)";
        assertThat(queuedFor(waiting.getUser(), EmailKind.WAITLIST_ENROLLED)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("Вы записаны: " + course);
            assertThat(e.getBody()).contains("освободилось место").contains(java.time.LocalDate.now(clock).toString())
                    .contains("https://lms.example.test/courses/" + a.getId())
                    .contains("меняет список курсов").doesNotContain("код");
        });
        assertThat(EmailKind.WAITLIST_ENROLLED.canTurnOff()).isFalse();
    }

    @Test
    void whoLosesTheirWaitlistPlaceIsToldWhy() {
        var term = em.find(com.educationalproject.studentlms.entity.Semester.class, a.getSemester().getId());
        term.setDropDeadline(java.time.LocalDate.now(clock));
        em.find(com.educationalproject.studentlms.entity.CourseSection.class, a.getId()).setCapacity(2);
        Student over = f.student("Over");
        Student passed = f.student("Passed");
        em.find(User.class, over.getUser().getId()).setLanguage("ru");
        em.flush();
        waitlist.join(over.getUser().getEmail(), a.getId());
        waitlist.join(passed.getUser().getEmail(), a.getId());
        // Since joining: one filled their semester, the other passed the course.
        term.setCreditLimit(4);
        f.enroll(over, f.section(f.course("MA"), "A"), "ACTIVE");
        CourseSection done = f.section(a.getCourse(), "Z");
        done.setGradesSubmittedAt(java.time.LocalDateTime.now(clock));
        done.setSemester(f.persist(new com.educationalproject.studentlms.entity.Semester(), s -> {
            s.setAcademicYear(f.year);
            s.setName("Past " + f.tag);
            s.setStartDate(java.time.LocalDate.of(2025, 9, 1));
            s.setEndDate(java.time.LocalDate.of(2026, 1, 15));
        }));
        var e1 = f.enroll(passed, done, "ACTIVE");
        e1.setFinalGrade(new BigDecimal("85"));
        e1.setLetterGrade("B");
        em.flush();

        DbFixture.loginAs(ali.getUser());
        studentEnrollments.drop(ali.getUser().getEmail(), a.getId());

        String course = a.getCourse().getCourseCode() + " Course CS (группа A)";
        assertThat(queuedFor(over.getUser(), EmailKind.WAITLIST_LOST)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("Вы потеряли место в листе ожидания: " + course);
            assertThat(e.getBody()).contains("Причина:").contains("лимит — 4").contains("https://lms.example.test/enroll")
                    .contains("потому что были в листе ожидания").doesNotContain("limit");
        });
        // Emails never contain a grade.
        assertThat(queuedFor(passed.getUser(), EmailKind.WAITLIST_LOST)).singleElement().satisfies(e ->
                assertThat(e.getBody()).contains("You have already passed this course").doesNotContain("grade"));
        assertThat(waitlist.queueOf(a.getId())).isEmpty();
        assertThat(queuedFor(over.getUser(), EmailKind.WAITLIST_ENROLLED)).isEmpty();
    }

    @Test
    void eachStudentGetsTheEmailInTheirOwnLanguage() {
        em.find(User.class, ali.getUser().getId()).setLanguage("ru");
        em.find(User.class, leyla.getUser().getId()).setLanguage("az");
        em.flush();
        CreateAssessmentRequest r = new CreateAssessmentRequest();
        r.setCourseSectionId(a.getId());
        r.setTitle("Quiz 1");
        r.setType("QUIZ");
        r.setMaxPoints(new BigDecimal("10"));
        r.setWeight(new BigDecimal("20"));
        r.setDueDate("2026-12-20T23:59");
        assessments.createAssessment(teacherEmail, r);

        String code = a.getCourse().getCourseCode();
        assertThat(queuedFor(ali.getUser(), EmailKind.NEW_ASSESSMENT)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("Новое задание: Quiz 1 (" + code + ")");
            assertThat(e.getBody()).startsWith("Здравствуйте, Test!")
                    .contains("Срок сдачи: 20 декабря 2026, 23:59.")
                    .contains("Чтобы отключить: https://lms.example.test/account");
        });
        assertThat(queuedFor(leyla.getUser(), EmailKind.NEW_ASSESSMENT)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("Yeni tapşırıq: Quiz 1 (" + code + ")");
            assertThat(e.getBody()).startsWith("Salam, Test,").contains("Son tarix: 20 dekabr 2026, 23:59.");
        });
    }

    @Test
    void anAnnouncementIsEmailedOnceWithoutItsText() {
        em.find(User.class, leyla.getUser().getId()).setLanguage("az");
        em.flush();
        var posted = announcements.post(teacherEmail,
                new AnnouncementService.NewAnnouncement(a.getId(), "No class on Friday", "The room is being painted."));
        announcements.edit(teacherEmail, posted.announcementId(),
                new AnnouncementService.EditAnnouncement("No class on Friday", "Painted, back on Monday.", posted.version()));

        String code = a.getCourse().getCourseCode();
        assertThat(queuedFor(ali.getUser(), EmailKind.ANNOUNCEMENT)).as("an edit sends no email").singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("New announcement: No class on Friday (" + code + ")");
            assertThat(e.getBody()).contains("https://lms.example.test/courses/" + a.getId() + "?tab=announcements")
                    .doesNotContain("ainted");
        });
        assertThat(queuedFor(leyla.getUser(), EmailKind.ANNOUNCEMENT)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("Yeni elan: No class on Friday (" + code + ")");
            assertThat(e.getBody()).contains("elan yerl\u0259\u015fdirdi").doesNotContain("Your teacher");
        });
        assertThat(queuedFor(dropped.getUser())).isEmpty();
    }

    @Test
    void aFirstGradeIsEmailedWithoutTheScoreAndACorrectionIsNot() {
        settings.update(leyla.getUser().getEmail(), new UpdateEmailSettings(List.of("WORK_GRADED")));
        em.find(User.class, ali.getUser().getId()).setLanguage("ru");
        var exam = f.assessment(a, "Final in class", "10");
        em.flush();
        GradeSubmissionRequest r = new GradeSubmissionRequest();
        r.setAssessmentId(exam.getId());
        r.setStudentId(leyla.getId());
        r.setScore(new BigDecimal("7.25"));
        r.setFeedback("Careful with signs");
        submissions.grade(teacherEmail, r);
        r.setStudentId(ali.getId());
        var graded = submissions.grade(teacherEmail, r);

        GradeSubmissionRequest again = new GradeSubmissionRequest();
        again.setSubmissionId(graded.getSubmissionId());
        again.setVersion(graded.getVersion());
        again.setScore(new BigDecimal("8"));
        submissions.grade(teacherEmail, again);

        assertThat(queuedFor(ali.getUser(), EmailKind.WORK_GRADED)).as("a correction sends no email").singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("Оценено: Final in class (" + a.getCourse().getCourseCode() + ")");
            assertThat(e.getBody()).contains("/courses/" + a.getId() + "?tab=assessments&assessment=" + exam.getId())
                    .doesNotContain("7.25").doesNotContain("signs").doesNotContain("Your teacher");
        });
        assertThat(queuedFor(leyla.getUser())).as("turned off").isEmpty();
    }

    @Test
    void aNewAssessmentReachesStudentsWhoHaveNotTurnedItOff() {
        settings.update(leyla.getUser().getEmail(), new UpdateEmailSettings(List.of("NEW_ASSESSMENT")));
        CreateAssessmentRequest r = new CreateAssessmentRequest();
        r.setCourseSectionId(a.getId());
        r.setTitle("Quiz 1");
        r.setType("QUIZ");
        r.setMaxPoints(new BigDecimal("10"));
        r.setWeight(new BigDecimal("20"));
        r.setDueDate("2026-12-20T23:59");
        assessments.createAssessment(teacherEmail, r);

        assertThat(queuedFor(ali.getUser(), EmailKind.NEW_ASSESSMENT)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("New assessment: Quiz 1 (" + a.getCourse().getCourseCode() + ")");
            assertThat(e.getBody()).contains("It is due on 20 Dec 2026, 23:59.");
        });
        assertThat(queuedFor(leyla.getUser())).as("turned off").isEmpty();

        // A refused assessment (weights over 100%) queues nothing.
        r.setTitle("Too heavy");
        r.setWeight(new BigDecimal("90"));
        assertThatThrownBy(() -> assessments.createAssessment(teacherEmail, r)).isInstanceOf(RuntimeException.class);
        assertThat(queuedFor(ali.getUser(), EmailKind.NEW_ASSESSMENT)).hasSize(1);
    }

    @Test
    void absentOnceIsOneEmailAndOtherMarksNone() {
        Classroom room = f.room("101");
        ClassSchedule mon = f.schedule(a, room, "MONDAY");
        attendance.markAttendance(teacherEmail, mark(mon, "2026-09-07", "PRESENT"));
        assertThat(queuedFor(ali.getUser())).isEmpty();
        attendance.markAttendance(teacherEmail, mark(mon, "2026-09-07", "ABSENT"));
        attendance.markAttendance(teacherEmail, mark(mon, "2026-09-07", "ABSENT"));
        assertThat(queuedFor(ali.getUser(), EmailKind.ABSENT)).singleElement()
                .satisfies(e -> assertThat(e.getBody()).contains("on 2026-09-07").contains("/attendance"));
    }

    @Test
    void tooManyAbsencesWarnOnceUntilBackUnderTheLimit() {
        em.find(User.class, ali.getUser().getId()).setLanguage("ru");
        ClassSchedule mon = f.schedule(a, f.room("102"), "MONDAY");
        // 1 absence of 3 marked classes: fewer than 4 marked, so no warning yet.
        attendance.markAttendance(teacherEmail, mark(mon, "2026-09-07", "ABSENT"));
        attendance.markAttendance(teacherEmail, mark(mon, "2026-09-14", "PRESENT"));
        attendance.markAttendance(teacherEmail, mark(mon, "2026-09-21", "LATE"));
        assertThat(queuedFor(ali.getUser(), EmailKind.ATTENDANCE_WARNING)).isEmpty();

        // 1 of 4 is 25%: at the limit.
        attendance.markAttendance(teacherEmail, mark(mon, "2026-09-28", "EXCUSED"));
        assertThat(queuedFor(ali.getUser(), EmailKind.ATTENDANCE_WARNING)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).startsWith("Слишком много пропусков: ");
            assertThat(e.getBody()).contains("Вы пропустили 1 из 4").contains("25%").contains("/attendance");
        });
        assertThat(queuedFor(nigar.getUser(), EmailKind.STUDENT_ABSENCES)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).startsWith("Too many absences: " + ali.getUser().getFirstName());
            assertThat(e.getBody()).contains("was absent from 1 of the 4 classes").contains("/sections/" + a.getId());
        });

        // Still over: no new email.
        attendance.markAttendance(teacherEmail, mark(mon, "2026-10-05", "ABSENT"));
        assertThat(queuedFor(ali.getUser(), EmailKind.ATTENDANCE_WARNING)).hasSize(1);
        em.flush();
        assertThat(timetable.getAttendance(ali.getUser().getEmail(), a.getId())).singleElement().satisfies(r -> {
            assertThat(r.isOverAbsenceLimit()).isTrue();
            assertThat(r.getWarnPercent()).isEqualTo(25);
        });
        assertThat(workspace.students(teacherEmail, a.getId())).filteredOn(s -> s.studentId().equals(ali.getId()))
                .singleElement().satisfies(s -> {
                    assertThat(s.absent()).isEqualTo(2);
                    assertThat(s.marked()).isEqualTo(5);
                    assertThat(s.overAbsenceLimit()).isTrue();
                });

        // Corrected to present: back under, so the warning is forgotten...
        attendance.markAttendance(teacherEmail, mark(mon, "2026-09-07", "PRESENT"));
        attendance.markAttendance(teacherEmail, mark(mon, "2026-10-05", "PRESENT"));
        assertThat(timetable.getAttendance(ali.getUser().getEmail(), a.getId()).get(0).isOverAbsenceLimit()).isFalse();
        // ...and going over again warns again: 2 of 7.
        attendance.markAttendance(teacherEmail, mark(mon, "2026-10-12", "ABSENT"));
        attendance.markAttendance(teacherEmail, mark(mon, "2026-10-19", "ABSENT"));
        assertThat(queuedFor(ali.getUser(), EmailKind.ATTENDANCE_WARNING)).hasSize(2);
        assertThat(queuedFor(nigar.getUser(), EmailKind.STUDENT_ABSENCES)).hasSize(2);
    }

    @Test
    void aReviewedExamPaperTellsItsTeacher() {
        ExamSubmission paper = f.persist(new ExamSubmission(), x -> {
            x.setTeacher(nigar);
            x.setCourseSection(a);
            x.setExamType("MIDTERM");
            x.setFileUrl("https://files.example.test/midterm.pdf");
            x.setStatus(ExamSubmission.ExamStatus.PENDING);
        });
        ReviewExamRequest r = new ReviewExamRequest();
        r.setDecision("REJECTED");
        r.setComment("Question 3 is unclear");
        exams.review(paper.getId(), r);
        assertThat(queuedFor(nigar.getUser(), EmailKind.EXAM_REVIEWED)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).startsWith("Exam paper rejected:");
            assertThat(e.getBody()).doesNotContain("Question 3");
        });
    }

    @Test
    void messagesEmailAtMostOncePerConversationPerHourAndNeverTheirText() {
        DbFixture.loginAs(ali.getUser());
        StartConversationRequest start = new StartConversationRequest();
        start.setRecipientId(nigar.getUser().getId());
        Integer conversation = messaging.startConversation(ali.getUser().getEmail(), start).getConversationId();
        for (String text : List.of("Secret question about my grade", "And another one")) {
            SendMessageRequest m = new SendMessageRequest();
            m.setMessageText(text);
            messaging.sendMessage(ali.getUser().getEmail(), conversation, m);
        }
        assertThat(queuedFor(nigar.getUser(), EmailKind.NEW_MESSAGE)).singleElement().satisfies(e -> {
            assertThat(e.getSubject()).isEqualTo("New message from Test Aliyev");
            assertThat(e.getBody()).doesNotContain("Secret").contains("/messages/" + conversation);
        });
        assertThat(queuedFor(ali.getUser())).as("not to the sender").isEmpty();
    }

    @Test
    void dueSoonRemindsOnlyThoseWhoHaveNotHandedInAndOnlyOnce() {
        Assessment soon = f.assessment(a, "Essay", "30");
        soon.setDueDate(LocalDateTime.now().plusHours(10));
        Assessment later = f.assessment(a, "Project", "30");
        later.setDueDate(LocalDateTime.now().plusDays(5));
        f.persist(new Submission(), s -> {
            s.setStudent(leyla);
            s.setAssessment(soon);
            s.setTextAnswer("done");
            s.setSubmittedAt(LocalDateTime.now());
            s.setStatus("SUBMITTED");
        });
        em.flush();

        reminders.remind();
        reminders.remind();
        assertThat(queuedFor(ali.getUser(), EmailKind.DUE_SOON)).singleElement()
                .satisfies(e -> assertThat(e.getSubject()).startsWith("Due soon: Essay"));
        assertThat(queuedFor(leyla.getUser(), EmailKind.DUE_SOON)).as("handed in").isEmpty();
        assertThat(queuedFor(dropped.getUser())).isEmpty();
    }

    @Test
    void anEmailIsQueuedOnlyInsideTheChangesTransaction() {
        // Called from a test transaction it works; the MANDATORY rule itself is checked in NotificationsTest.
        assertThat(notifications.send(ali.getUser(), EmailKind.ABSENT, "s", "t", "/")).isTrue();
    }

    // ---------- login codes ----------

    @Test
    void aLoginCodeIsEmailedOnlyWhenAskedAndForgottenOnceSent() {
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));
        assertThat(accounts.issueCode(ali.getUser().getId()).emailed()).isFalse();
        assertThat(queuedFor(ali.getUser())).isEmpty();

        var code = accounts.issueCode(ali.getUser().getId(), true);
        assertThat(code.emailed()).isTrue();
        EmailOutbox e = queuedFor(ali.getUser(), EmailKind.ACCOUNT_CODE).getFirst();
        assertThat(e.getBody()).contains(code.code())
                .contains("because an administrator issued a login code").doesNotContain("To turn it off");

        sender.sendDue();
        em.flush();
        em.refresh(e);
        assertThat(e.getSentAt()).isNotNull();
        assertThat(e.getBody()).as("the code is not kept once sent").isNull();
        assertThat(mail.sent).anySatisfy(m -> {
            assertThat(m[0]).isEqualTo(ali.getUser().getEmail());
            assertThat(m[2]).contains(code.code());
        });
    }

    @Test
    void accountEmailsCannotBeTurnedOff() {
        assertThatThrownBy(() -> settings.update(ali.getUser().getEmail(), new UpdateEmailSettings(List.of("ACCOUNT_CODE"))))
                .hasMessage("Login codes for your account cannot be turned off");
        assertThatThrownBy(() -> settings.update(ali.getUser().getEmail(), new UpdateEmailSettings(List.of("EXAM_REVIEWED"))))
                .hasMessage("This account does not get EXAM_REVIEWED emails");
        assertThatThrownBy(() -> settings.update(ali.getUser().getEmail(), new UpdateEmailSettings(List.of("SPAM"))))
                .hasMessage("Unknown email kind: SPAM");

        var s = settings.update(ali.getUser().getEmail(), new UpdateEmailSettings(List.of("absent", "NEW_MESSAGE")));
        assertThat(s.emailEnabled()).isTrue();
        assertThat(s.kinds()).extracting(EmailSettingsService.KindSetting::kind)
                .containsExactly("ACCOUNT_CODE", "GRADES_AVAILABLE", "EXAM_RETAKE", "WORK_GRADED", "NEW_ASSESSMENT", "ANNOUNCEMENT", "DUE_SOON", "ABSENT", "ATTENDANCE_WARNING", "WAITLIST_ENROLLED", "WAITLIST_LOST", "NEW_MESSAGE");
        assertThat(s.kinds()).filteredOn(k -> !k.on()).extracting(EmailSettingsService.KindSetting::kind)
                .containsExactlyInAnyOrder("ABSENT", "NEW_MESSAGE");
        // Turning one back on.
        s = settings.update(ali.getUser().getEmail(), new UpdateEmailSettings(List.of("NEW_MESSAGE")));
        assertThat(s.kinds()).filteredOn(k -> !k.on()).extracting(EmailSettingsService.KindSetting::kind)
                .containsExactly("NEW_MESSAGE");
        assertThat(notifications.send(ali.getUser(), EmailKind.NEW_MESSAGE, "s", "t", "/")).isFalse();
        assertThat(notifications.send(ali.getUser(), EmailKind.ABSENT, "s", "t", "/")).isTrue();
        // A deactivated account gets nothing.
        ali.getUser().setIsActive(false);
        assertThat(notifications.send(ali.getUser(), EmailKind.ABSENT, "s", "t", "/")).isFalse();
    }

    // ---------- sending, retrying, giving up ----------

    @Test
    void aFailedSendIsRetriedLaterAndGivenUpAfterADay() {
        notifications.send(ali.getUser(), EmailKind.ABSENT, "First", "t", "/");
        EmailOutbox e = queuedFor(ali.getUser()).getFirst();
        mail.down = true;
        LocalDateTime before = LocalDateTime.now().withNano(0);
        sender.sendDue();
        em.flush();
        em.refresh(e);
        assertThat(e.getSentAt()).isNull();
        assertThat(e.getFailedAt()).isNull();
        assertThat(e.getAttempts()).isEqualTo(1);
        assertThat(e.getLastError()).isEqualTo("Connection refused");
        assertThat(e.getSendAfter()).isBetween(before.plusMinutes(1), before.plusMinutes(1).plusSeconds(30));

        // Not due yet: another run leaves it alone.
        sender.sendDue();
        em.flush();
        em.refresh(e);
        assertThat(e.getAttempts()).isEqualTo(1);

        // Due again, and queued more than a day ago: given up.
        e.setSendAfter(LocalDateTime.now().minusMinutes(1));
        e.setCreatedAt(LocalDateTime.now().minusDays(1).minusMinutes(1));
        em.flush();
        sender.sendDue();
        em.flush();
        em.refresh(e);
        assertThat(e.getAttempts()).isEqualTo(2);
        assertThat(e.getFailedAt()).isNotNull();
        assertThat(e.getSentAt()).isNull();

        // Back up: the given-up email stays given up; a new one goes out.
        mail.down = false;
        notifications.send(ali.getUser(), EmailKind.ABSENT, "Second", "t", "/");
        em.flush();
        sender.sendDue();
        assertThat(mail.sent).filteredOn(m -> ours().contains(m[0])).extracting(m -> m[1]).containsExactly("Second");
        assertThat(settings.counts().failed()).isGreaterThanOrEqualTo(1);
        assertThat(settings.outbox("FAILED", 0, 50).items()).anySatisfy(row -> assertThat(row.id()).isEqualTo(e.getId()));
    }

    private AttendanceRequest mark(ClassSchedule s, String date, String status) {
        AttendanceRequest r = new AttendanceRequest();
        r.setScheduleId(s.getId());
        r.setStudentId(ali.getId());
        r.setDate(date);
        r.setStatus(status);
        return r;
    }
}
