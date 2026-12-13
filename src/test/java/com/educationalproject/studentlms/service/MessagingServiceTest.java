package com.educationalproject.studentlms.service;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import com.educationalproject.studentlms.dto.ConversationResponse;
import com.educationalproject.studentlms.dto.MessageResponse;
import com.educationalproject.studentlms.dto.SendMessageRequest;
import com.educationalproject.studentlms.dto.StartConversationRequest;
import com.educationalproject.studentlms.dto.UserSummaryResponse;
import com.educationalproject.studentlms.entity.Conversation;
import com.educationalproject.studentlms.entity.ConversationParticipant;
import com.educationalproject.studentlms.entity.Message;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.ConversationParticipantRepository;
import com.educationalproject.studentlms.repository.ConversationRepository;
import com.educationalproject.studentlms.repository.MessageRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessagingServiceTest {

    @Mock ConversationRepository conversationRepository;
    @Mock ConversationParticipantRepository participantRepository;
    @Mock MessageRepository messageRepository;
    @Mock UserRepository userRepository;
    @Mock EntityManager entityManager;

    @Mock com.educationalproject.studentlms.mail.Notifications notifications;
    @Mock com.educationalproject.studentlms.repository.MessageReportRepository reports;
    @Mock com.educationalproject.studentlms.repository.StudentRepository students;
    @Mock com.educationalproject.studentlms.repository.TeacherRepository teachers;
    @Mock com.educationalproject.studentlms.repository.BlockedWordRepository blockedWords;
    MessagingService service;

    private User alice;
    private User bob;
    private Conversation conversation;

    @BeforeEach
    void setUp() {
        service = new MessagingService(conversationRepository, participantRepository, messageRepository, userRepository,
                entityManager, notifications, new MessageFilter(blockedWords), reports, students, teachers,
                java.time.Clock.systemDefaultZone(), 15);
        alice = user(1, "Alice", "Smith", "alice@uni.edu", User.Role.STUDENT);
        bob = user(2, "Bob", "Jones", "bob@uni.edu", User.Role.TEACHER);
        conversation = new Conversation();
        conversation.setId(10);

        lenient().when(userRepository.findByEmail("alice@uni.edu")).thenReturn(Optional.of(alice));
        lenient().when(userRepository.findById(2)).thenReturn(Optional.of(bob));
    }

    // ---------- startConversation ----------

    @Test
    void startConversation_createsNewConversationWithBothParticipants() {
        when(conversationRepository.findSharedConversations(1, 2)).thenReturn(List.of());
        when(conversationRepository.saveAndFlush(any(Conversation.class))).thenReturn(conversation);
        when(participantRepository.findByConversationId(10))
                .thenReturn(List.of(participant(conversation, alice), participant(conversation, bob)));

        ConversationResponse response = service.startConversation("alice@uni.edu", startRequest(2));

        ArgumentCaptor<ConversationParticipant> captor = ArgumentCaptor.forClass(ConversationParticipant.class);
        verify(participantRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(p -> p.getUser().getId()).containsExactly(1, 2);

        assertThat(response.getConversationId()).isEqualTo(10);
        assertThat(response.getOtherUserId()).isEqualTo(2);
        assertThat(response.getOtherUserName()).isEqualTo("Bob Jones");
        assertThat(response.getOtherUserRole()).isEqualTo("TEACHER");
    }

    @Test
    void startConversation_reusesExistingConversation() {
        when(conversationRepository.findSharedConversations(1, 2)).thenReturn(List.of(conversation));

        ConversationResponse response = service.startConversation("alice@uni.edu", startRequest(2));

        assertThat(response.getConversationId()).isEqualTo(10);
        verify(conversationRepository, never()).saveAndFlush(any());
        verify(participantRepository, never()).save(any());
    }

    @Test
    void startConversation_rejectsMissingRecipient() {
        assertThatThrownBy(() -> service.startConversation("alice@uni.edu", startRequest(null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("recipientId is required");
    }

    @Test
    void startConversation_rejectsSelf() {
        assertThatThrownBy(() -> service.startConversation("alice@uni.edu", startRequest(1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("yourself");
    }

    @Test
    void startConversation_rejectsUnknownRecipient() {
        when(userRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.startConversation("alice@uni.edu", startRequest(99)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("User not found");
    }

    @Test
    void startConversation_rejectsInactiveRecipient() {
        bob.setIsActive(false);

        assertThatThrownBy(() -> service.startConversation("alice@uni.edu", startRequest(2)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not active");
    }

    // ---------- sendMessage ----------

    @Test
    void sendMessage_savesTrimmedTextFromSender() {
        participantOf(10, alice);
        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId(100);
            return m;
        });

        MessageResponse response = service.sendMessage("alice@uni.edu", 10, sendRequest("  Hello Bob  ", null));

        assertThat(response.getMessageId()).isEqualTo(100);
        assertThat(response.getMessageText()).isEqualTo("Hello Bob");
        assertThat(response.getSenderId()).isEqualTo(1);
        assertThat(response.getSenderName()).isEqualTo("Alice Smith");
        assertThat(response.getIsRead()).isFalse();
    }

    @Test
    void sendMessage_acceptsFileWithoutText() {
        participantOf(10, alice);
        when(messageRepository.saveAndFlush(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        MessageResponse response = service.sendMessage("alice@uni.edu", 10, sendRequest(null, "https://files/x.pdf"));

        assertThat(response.getMessageText()).isNull();
        assertThat(response.getFileUrl()).isEqualTo("https://files/x.pdf");
    }

    @Test
    void sendMessage_rejectsBlankMessage() {
        participantOf(10, alice);

        assertThatThrownBy(() -> service.sendMessage("alice@uni.edu", 10, sendRequest("   ", "")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("needs text, a file URL or a task");
        verify(messageRepository, never()).saveAndFlush(any());
    }

    @Test
    void sendMessage_rejectsTooLongFileUrl() {
        participantOf(10, alice);

        assertThatThrownBy(() -> service.sendMessage("alice@uni.edu", 10, sendRequest(null, "x".repeat(501))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("500");
    }

    @Test
    void sendMessage_forbiddenForNonParticipant() {
        when(conversationRepository.findById(10)).thenReturn(Optional.of(conversation));
        when(participantRepository.existsByConversationIdAndUserId(10, 1)).thenReturn(false);

        assertThatThrownBy(() -> service.sendMessage("alice@uni.edu", 10, sendRequest("hi", null)))
                .isInstanceOf(SecurityException.class);
        verify(messageRepository, never()).saveAndFlush(any());
    }

    @Test
    void sendMessage_unknownConversation() {
        when(conversationRepository.findById(404)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.sendMessage("alice@uni.edu", 404, sendRequest("hi", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Conversation not found");
    }

    // ---------- getMessages ----------

    @Test
    void getMessages_marksIncomingAsReadAndReturnsTheNewestOldestFirst() {
        participantOf(10, alice);
        Message m1 = message(1, bob, "Hi Alice");
        Message m2 = message(2, alice, "Hi Bob");
        // One more than asked for is fetched, to know whether older ones exist.
        when(messageRepository.findNewest(10, null, PageRequest.of(0, 51))).thenReturn(List.of(m2, m1));

        MessagingService.MessageSlice slice = service.getMessages("alice@uni.edu", 10, null, null);

        verify(messageRepository).markReadForRecipient(10, 1);
        assertThat(slice.items()).extracting(MessageResponse::getMessageText).containsExactly("Hi Alice", "Hi Bob");
        assertThat(slice.hasOlder()).isFalse();
    }

    @Test
    void getMessages_goesBackFromAMessageAndSaysWhetherThereAreOlderOnes() {
        participantOf(10, alice);
        Message m7 = message(7, bob, "seven");
        Message m6 = message(6, alice, "six");
        Message m5 = message(5, bob, "five");
        when(messageRepository.findNewest(10, 8, PageRequest.of(0, 3))).thenReturn(List.of(m7, m6, m5));

        MessagingService.MessageSlice slice = service.getMessages("alice@uni.edu", 10, 8, 2);

        assertThat(slice.items()).extracting(MessageResponse::getMessageText).containsExactly("six", "seven");
        assertThat(slice.hasOlder()).isTrue();
    }

    @Test
    void getMessages_refusesAnImpossibleSize() {
        participantOf(10, alice);

        assertThatThrownBy(() -> service.getMessages("alice@uni.edu", 10, null, 500))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("size must be between 1 and 200");
    }

    @Test
    void getMessages_forbiddenForNonParticipant() {
        when(conversationRepository.findById(10)).thenReturn(Optional.of(conversation));
        when(participantRepository.existsByConversationIdAndUserId(10, 1)).thenReturn(false);

        assertThatThrownBy(() -> service.getMessages("alice@uni.edu", 10, null, null))
                .isInstanceOf(SecurityException.class);
        verify(messageRepository, never()).markReadForRecipient(anyInt(), anyInt());
    }

    // ---------- getMyConversations ----------

    @Test
    void getMyConversations_includesLastMessageAndUnreadCount() {
        when(conversationRepository.findPageForUser(1, PageRequest.of(0, 50)))
                .thenReturn(new PageImpl<>(List.of(conversation), PageRequest.of(0, 50), 1));
        when(participantRepository.findByConversationId(10))
                .thenReturn(List.of(participant(conversation, alice), participant(conversation, bob)));
        when(messageRepository.findFirstByConversationIdOrderByIdDesc(10))
                .thenReturn(Optional.of(message(5, bob, "See you tomorrow")));
        when(messageRepository.countByConversationIdAndSenderIdNotAndIsReadFalse(10, 1)).thenReturn(3L);

        List<ConversationResponse> result = service.getMyConversations("alice@uni.edu", null, null).items();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getOtherUserName()).isEqualTo("Bob Jones");
        assertThat(result.get(0).getLastMessage()).isEqualTo("See you tomorrow");
        assertThat(result.get(0).getUnreadCount()).isEqualTo(3);
    }

    // ---------- searchUsers ----------

    @Test
    void searchUsers_returnsMatchesExcludingMe() {
        when(userRepository.searchActiveUsers(eq("bob"), eq(1), any(Pageable.class))).thenReturn(List.of(bob));

        List<UserSummaryResponse> result = service.searchUsers("alice@uni.edu", "  bob ");

        assertThat(result).singleElement().satisfies(u -> {
            assertThat(u.getUserId()).isEqualTo(2);
            assertThat(u.getFullName()).isEqualTo("Bob Jones");
            assertThat(u.getRole()).isEqualTo("TEACHER");
        });
    }

    @Test
    void searchUsers_rejectsTooShortQuery() {
        assertThatThrownBy(() -> service.searchUsers("alice@uni.edu", " b "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 2 characters");
        verify(userRepository, never()).searchActiveUsers(anyString(), anyInt(), any());
    }

    // ---------- helpers ----------

    private void participantOf(int conversationId, User user) {
        when(conversationRepository.findById(conversationId)).thenReturn(Optional.of(conversation));
        when(participantRepository.existsByConversationIdAndUserId(conversationId, user.getId())).thenReturn(true);
    }

    private static User user(int id, String first, String last, String email, User.Role role) {
        User u = new User();
        u.setId(id);
        u.setFirstName(first);
        u.setLastName(last);
        u.setEmail(email);
        u.setRole(role);
        u.setIsActive(true);
        return u;
    }

    private static ConversationParticipant participant(Conversation c, User u) {
        ConversationParticipant p = new ConversationParticipant();
        p.setConversation(c);
        p.setUser(u);
        return p;
    }

    private Message message(int id, User sender, String text) {
        Message m = new Message();
        m.setId(id);
        m.setConversation(conversation);
        m.setSender(sender);
        m.setMessageText(text);
        m.setIsRead(false);
        return m;
    }

    private static StartConversationRequest startRequest(Integer recipientId) {
        StartConversationRequest r = new StartConversationRequest();
        r.setRecipientId(recipientId);
        return r;
    }

    private static SendMessageRequest sendRequest(String text, String fileUrl) {
        SendMessageRequest r = new SendMessageRequest();
        r.setMessageText(text);
        r.setFileUrl(fileUrl);
        return r;
    }
}
