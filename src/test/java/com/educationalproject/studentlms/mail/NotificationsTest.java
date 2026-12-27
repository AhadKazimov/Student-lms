package com.educationalproject.studentlms.mail;

import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.EmailOptOutRepository;
import com.educationalproject.studentlms.repository.EmailOutboxRepository;
import com.educationalproject.studentlms.repository.UserNotificationRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.IllegalTransactionStateException;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verifyNoInteractions;

/** The rules around queuing that need no database rows. */
@SpringBootTest
class NotificationsTest {

    @Autowired Notifications notifications;
    @Autowired OutboxSender sender;
    @Autowired DueSoonReminders reminders;

    private static User student() {
        User u = new User();
        u.setId(1);
        u.setEmail("ali@uni.edu");
        u.setFirstName("Ali");
        u.setRole(User.Role.STUDENT);
        u.setIsActive(true);
        return u;
    }

    @Test
    void anEmailCanOnlyBeQueuedInsideTheChangesTransaction() {
        assertThatThrownBy(() -> notifications.send(student(), EmailKind.ABSENT, "s", "t", "/"))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void withEmailOffOnlyTheListInTheAppIsWritten() {
        UserNotificationRepository list = mock(UserNotificationRepository.class);
        EmailOutboxRepository outbox = mock(EmailOutboxRepository.class);
        EmailOptOutRepository optOuts = mock(EmailOptOutRepository.class);
        Notifications off = new Notifications(outbox, optOuts, new MailSettings(false, "x <x@x>", "http://x"),
                Clock.systemDefaultZone(), mock(EntityManager.class), list);
        assertThat(off.send(student(), EmailKind.ABSENT, "s", "t", "/")).isFalse();
        assertThat(off.sendCode(student(), "ABCD-EFGH-JKMN", null)).isFalse();
        assertThat(off.sendOncePer(student(), EmailKind.NEW_MESSAGE, "s", "t", "/", "c:1", null)).isFalse();
        verifyNoInteractions(outbox, optOuts);
        // The absence, but neither the login code nor the message.
        verify(list).save(argThat(n -> n.getKind().equals("ABSENT") && n.getUserId() == 1 && n.getReadAt() == null));
        verifyNoMoreInteractions(list);
        // The app's own setting is off by default, so the background jobs send nothing.
        assertThat(sender.sendDue()).isZero();
        assertThat(reminders.remind()).isZero();
    }

    @Test
    void eachKindGoesOnlyToItsAudience() {
        assertThat(EmailKind.GRADES_AVAILABLE.isFor(User.Role.STUDENT)).isTrue();
        assertThat(EmailKind.GRADES_AVAILABLE.isFor(User.Role.TEACHER)).isFalse();
        assertThat(EmailKind.EXAM_REVIEWED.isFor(User.Role.TEACHER)).isTrue();
        assertThat(EmailKind.NEW_MESSAGE.isFor(User.Role.ADMIN)).isTrue();
        assertThat(EmailKind.ACCOUNT_CODE.canTurnOff()).isFalse();
    }
}
