package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ConversationResponse;
import com.educationalproject.studentlms.dto.MessageResponse;
import com.educationalproject.studentlms.dto.SendMessageRequest;
import com.educationalproject.studentlms.dto.StartConversationRequest;
import com.educationalproject.studentlms.dto.TaskLinkView;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Message;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Editing and deleting your own messages, reports and removal by an admin, the word filter, tasks linked in
 * messages, and deleting old messages. Runs against the real MySQL database; every test is rolled back.
 */
@SpringBootTest
@Transactional
class MessageFeaturesDbTest {

    @Autowired MessagingService messaging;
    @Autowired MessageModerationService moderation;
    @Autowired MessageCleanup cleanup;
    @Autowired EntityManager em;

    DbFixture f;
    Student student;
    Teacher teacher;
    User admin;
    Integer conversationId;

    @BeforeEach
    void setUp() {
        f = new DbFixture(em);
        student = f.student("Stu");
        teacher = f.teacher("Tea");
        admin = f.user("Adm", User.Role.ADMIN);
        conversationId = start(student.getUser(), teacher.getUser());
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    // ---------- the word filter ----------

    @Test
    void aMessageWithABlockedWordIsRefusedAndNotSaved() {
        for (String text : List.of("this is shit", "you are an IDIOT", "f u c k this", "sh1t", "what a fuuuucking mess",
                "Piss   off please")) {
            assertThatThrownBy(() -> send(student.getUser(), text))
                    .as(text).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("not allowed");
        }
        assertThat(messages()).isEmpty();
    }

    @Test
    void ordinaryWordsThatContainABlockedOneAreAllowed() {
        for (String text : List.of("I passed the class assessment", "Retardation of the cart is 2 m/s²",
                "Homework 1 is in my folder", "Scunthorpe is a town")) {
            send(student.getUser(), text);
        }
        assertThat(messages()).hasSize(4);
    }

    @Test
    void anEditCannotSneakABlockedWordIn() {
        MessageResponse m = send(student.getUser(), "Hello");
        assertThatThrownBy(() -> messaging.editMessage(student.getUser().getEmail(), m.getMessageId(), "hello moron"))
                .hasMessageContaining("not allowed");
    }

    @Test
    void anAdminCanAddAndRemoveBlockedWords() {
        DbFixture.loginAs(admin);
        var word = moderation.addBlockedWord("  Lazybones* ");
        assertThat(word.word()).isEqualTo("lazybones*");
        assertThatThrownBy(() -> send(student.getUser(), "you lazybonesss")).hasMessageContaining("lazybones");
        moderation.removeBlockedWord(word.id());
        send(student.getUser(), "you lazybones");
        assertThat(audit("BLOCKED_WORD_ADDED", word.id())).isEqualTo(1);
        assertThat(audit("BLOCKED_WORD_REMOVED", word.id())).isEqualTo(1);
    }

    @Test
    void aBlockedWordWithADoubleLetterDoesNotBlockTheShorterWord() {
        DbFixture.loginAs(admin);
        moderation.addBlockedWord("ass");
        send(student.getUser(), "as soon as I pass the class");
        for (String text : List.of("you ass", "asssss", "a s s", "a.ss.s")) {
            assertThatThrownBy(() -> send(student.getUser(), text)).as(text).hasMessageContaining("not allowed");
        }
    }

    @Test
    void nobodyCanWriteToADeactivatedAccount() {
        em.find(User.class, teacher.getUser().getId()).setIsActive(false);
        assertThatThrownBy(() -> send(student.getUser(), "Hello?")).hasMessage("This user is not active");
    }

    // ---------- edit and delete within 15 minutes ----------

    @Test
    void theSenderCanEditWithinTheWindowAndTheOtherPersonSeesItWasEdited() {
        MessageResponse sent = send(student.getUser(), "Helo");
        assertThat(sent.getEditableUntil()).isNotNull();

        messaging.editMessage(student.getUser().getEmail(), sent.getMessageId(), "Hello");
        f.flushAndClear();

        MessageResponse seen = thread(teacher.getUser()).get(0);
        assertThat(seen.getMessageText()).isEqualTo("Hello");
        assertThat(seen.getEditedAt()).isNotNull();
        assertThat(seen.getEditableUntil()).as("not theirs to edit").isNull();
    }

    @Test
    void someoneElsesMessageCannotBeEditedOrDeleted() {
        MessageResponse sent = send(student.getUser(), "Hello");
        assertThatThrownBy(() -> messaging.editMessage(teacher.getUser().getEmail(), sent.getMessageId(), "changed"))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> messaging.deleteMessage(teacher.getUser().getEmail(), sent.getMessageId()))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void afterFifteenMinutesAMessageCanNoLongerBeChanged() {
        MessageResponse sent = send(student.getUser(), "Hello");
        age(sent.getMessageId(), "INTERVAL 16 MINUTE");

        assertThatThrownBy(() -> messaging.editMessage(student.getUser().getEmail(), sent.getMessageId(), "Hi"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("within 15 minutes");
        assertThatThrownBy(() -> messaging.deleteMessage(student.getUser().getEmail(), sent.getMessageId()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(thread(student.getUser()).get(0).getEditableUntil()).isNull();
    }

    @Test
    void aDeletedMessageStaysAsAPlaceholder() {
        MessageResponse sent = send(student.getUser(), "Sent to the wrong person");
        messaging.deleteMessage(student.getUser().getEmail(), sent.getMessageId());
        f.flushAndClear();

        MessageResponse seen = thread(teacher.getUser()).get(0);
        assertThat(seen.isDeleted()).isTrue();
        assertThat(seen.isRemovedByAdmin()).isFalse();
        assertThat(seen.getMessageText()).isNull();
        assertThat(conversationOf(teacher.getUser()).getLastMessage()).isEqualTo("Message deleted");
    }

    // ---------- reports and removal by an admin ----------

    @Test
    void aReportedMessageCanBeRemovedByAnAdminWithAReason() {
        MessageResponse sent = send(teacher.getUser(), "Something offensive");
        MessageResponse reported = messaging.reportMessage(student.getUser().getEmail(), sent.getMessageId(), "Rude");
        assertThat(reported.isReportedByMe()).isTrue();
        assertThat(moderation.openReports(0, 50).items()).anySatisfy(r -> {
            assertThat(r.messageId()).isEqualTo(sent.getMessageId());
            assertThat(r.messageText()).isEqualTo("Something offensive");
            assertThat(r.reason()).isEqualTo("Rude");
        });

        DbFixture.loginAs(admin);
        assertThatThrownBy(() -> moderation.remove(admin.getEmail(), sent.getMessageId(), " "))
                .hasMessageContaining("reason");
        moderation.remove(admin.getEmail(), sent.getMessageId(), "Insulting a student");
        f.flushAndClear();

        MessageResponse seen = thread(student.getUser()).get(0);
        assertThat(seen.isDeleted()).isTrue();
        assertThat(seen.isRemovedByAdmin()).isTrue();
        assertThat(seen.getMessageText()).isNull();
        assertThat(moderation.openReports(0, 50).items()).noneMatch(r -> r.messageId().equals(sent.getMessageId()));
        String details = (String) em.createNativeQuery(
                        "SELECT CONCAT(reason, ' ', COALESCE(details, '')) FROM audit_log WHERE action = 'MESSAGE_REMOVED' AND entity_id = :id")
                .setParameter("id", sent.getMessageId()).getSingleResult();
        assertThat(details).contains("Insulting a student").doesNotContain("Something offensive");
    }

    @Test
    void theAdminStillReadsAReportedMessageItsSenderDeleted() {
        MessageResponse sent = send(teacher.getUser(), "Something offensive");
        messaging.reportMessage(student.getUser().getEmail(), sent.getMessageId(), "Rude");
        messaging.editMessage(teacher.getUser().getEmail(), sent.getMessageId(), "Something nice");
        messaging.deleteMessage(teacher.getUser().getEmail(), sent.getMessageId());
        f.flushAndClear();

        assertThat(moderation.openReports(0, 50).items()).filteredOn(r -> r.messageId().equals(sent.getMessageId()))
                .singleElement().satisfies(r -> {
                    assertThat(r.messageText()).isEqualTo("Something offensive");
                    assertThat(r.senderDeleted()).isTrue();
                });
        // The copy goes once the report is dealt with.
        DbFixture.loginAs(admin);
        moderation.remove(admin.getEmail(), sent.getMessageId(), "Insulting");
        f.flushAndClear();
        assertThat(em.createQuery("select r.reportedText from MessageReport r where r.message.id = :id", String.class)
                .setParameter("id", sent.getMessageId()).getSingleResult()).isNull();
    }

    @Test
    void yourOwnMessageCannotBeReportedAndADismissedReportLeavesTheMessage() {
        MessageResponse sent = send(teacher.getUser(), "Fine message");
        assertThatThrownBy(() -> messaging.reportMessage(teacher.getUser().getEmail(), sent.getMessageId(), null))
                .hasMessageContaining("own message");
        messaging.reportMessage(student.getUser().getEmail(), sent.getMessageId(), null);

        DbFixture.loginAs(admin);
        moderation.dismiss(admin.getEmail(), sent.getMessageId());
        f.flushAndClear();
        assertThat(thread(student.getUser()).get(0).getMessageText()).isEqualTo("Fine message");
        assertThat(audit("MESSAGE_REPORT_DISMISSED", sent.getMessageId())).isEqualTo(1);
    }

    // ---------- tasks linked in messages ----------

    @Test
    void aStudentLinksAHandedInTaskAndItOpensAtTheirWorkForTheTeacher() {
        CourseSection section = f.section(f.course("LNK"), "A");
        f.assign(teacher, section);
        f.enroll(student, section, "ACTIVE");
        Assessment hw = f.assessment(section, "Homework 3", "10");
        f.persist(new Submission(), s -> {
            s.setAssessment(hw);
            s.setStudent(student);
            s.setTextAnswer("done");
            s.setSubmittedAt(LocalDateTime.now().minusDays(2));
            s.setStatus("SUBMITTED");
        });
        // A course the teacher does not teach: not linkable in this conversation.
        CourseSection other = f.section(f.course("OTH"), "A");
        f.enroll(student, other, "ACTIVE");
        Assessment otherTask = f.assessment(other, "Other task", "10");

        List<TaskLinkView> linkable = messaging.linkableTasks(student.getUser().getEmail(), conversationId);
        assertThat(linkable).extracting(TaskLinkView::assessmentId).containsExactly(hw.getId());

        SendMessageRequest r = new SendMessageRequest();
        r.setMessageText("Could you check this one?");
        r.setAssessmentId(hw.getId());
        messaging.sendMessage(student.getUser().getEmail(), conversationId, r);
        f.flushAndClear();

        TaskLinkView forTeacher = thread(teacher.getUser()).get(0).getTask();
        assertThat(forTeacher.title()).isEqualTo("Homework 3");
        assertThat(forTeacher.submissionStatus()).isEqualTo("SUBMITTED");
        assertThat(forTeacher.studentId()).isEqualTo(student.getId());
        assertThat(forTeacher.openPath()).isEqualTo("/grading/" + hw.getId() + "?student=" + student.getId());
        TaskLinkView forStudent = thread(student.getUser()).get(0).getTask();
        assertThat(forStudent.openPath()).isEqualTo("/courses/" + section.getId() + "?assessment=" + hw.getId());

        SendMessageRequest bad = new SendMessageRequest();
        bad.setAssessmentId(otherTask.getId());
        assertThatThrownBy(() -> messaging.sendMessage(student.getUser().getEmail(), conversationId, bad))
                .hasMessageContaining("link a task");
    }

    @Test
    void thereIsNothingToLinkInAConversationWithAnAdmin() {
        Integer withAdmin = start(student.getUser(), admin);
        assertThat(messaging.linkableTasks(student.getUser().getEmail(), withAdmin)).isEmpty();
    }

    // ---------- deleting old messages ----------

    @Test
    void messagesOlderThanSixMonthsAreDeletedUnlessAReportIsOpen() {
        MessageResponse old = send(student.getUser(), "Old");
        MessageResponse oldReported = send(teacher.getUser(), "Old but reported");
        MessageResponse recent = send(student.getUser(), "Recent");
        messaging.reportMessage(student.getUser().getEmail(), oldReported.getMessageId(), null);
        age(old.getMessageId(), "INTERVAL 7 MONTH");
        age(oldReported.getMessageId(), "INTERVAL 7 MONTH");
        f.flushAndClear();

        cleanup.run();
        f.flushAndClear();

        assertThat(em.find(Message.class, old.getMessageId())).isNull();
        assertThat(em.find(Message.class, oldReported.getMessageId())).isNotNull();
        assertThat(em.find(Message.class, recent.getMessageId())).isNotNull();
    }

    @Test
    void theUnreadCountIsOfOthersMessagesInYourOwnConversations() {
        long before = messaging.unread(teacher.getUser().getEmail()).count();
        send(student.getUser(), "Hello");
        send(student.getUser(), "Are you there?");
        assertThat(messaging.unread(teacher.getUser().getEmail()).count()).isEqualTo(before + 2);
        // Not your own messages, and not other people's conversations.
        assertThat(messaging.unread(student.getUser().getEmail()).count()).isZero();
        assertThat(messaging.unread(admin.getEmail()).count()).isZero();
        // Opening the conversation reads them.
        thread(teacher.getUser());
        em.flush();
        assertThat(messaging.unread(teacher.getUser().getEmail()).count()).isEqualTo(before);
    }

    // ---------- helpers ----------

    private Integer start(User from, User to) {
        StartConversationRequest r = new StartConversationRequest();
        r.setRecipientId(to.getId());
        return messaging.startConversation(from.getEmail(), r).getConversationId();
    }

    private MessageResponse send(User from, String text) {
        SendMessageRequest r = new SendMessageRequest();
        r.setMessageText(text);
        return messaging.sendMessage(from.getEmail(), conversationId, r);
    }

    private List<MessageResponse> thread(User viewer) {
        return messaging.getMessages(viewer.getEmail(), conversationId, null, null).items();
    }

    private ConversationResponse conversationOf(User viewer) {
        return messaging.getMyConversations(viewer.getEmail(), 0, 50).items().stream()
                .filter(c -> c.getConversationId().equals(conversationId)).findFirst().orElseThrow();
    }

    private List<?> messages() {
        return em.createQuery("select m from Message m where m.conversation.id = :c")
                .setParameter("c", conversationId).getResultList();
    }

    private void age(Integer messageId, String interval) {
        em.flush();
        em.createNativeQuery("UPDATE messages SET sent_at = NOW() - " + interval + " WHERE id = :id")
                .setParameter("id", messageId).executeUpdate();
        em.createNativeQuery("UPDATE conversations SET created_at = NOW() - " + interval + " WHERE id = :id")
                .setParameter("id", conversationId).executeUpdate();
        em.clear();
    }

    private long audit(String action, Integer entityId) {
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM audit_log WHERE action = :a AND entity_id = :id")
                .setParameter("a", action).setParameter("id", entityId).getSingleResult()).longValue();
    }
}
