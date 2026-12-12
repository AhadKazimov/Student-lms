package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.util.Paging;
import com.educationalproject.studentlms.dto.PageView;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Service
public class MessagingService {

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final EntityManager entityManager;
    private final Notifications notifications;

    public MessagingService(ConversationRepository conversationRepository,
                            ConversationParticipantRepository participantRepository,
                            MessageRepository messageRepository,
                            UserRepository userRepository,
                            EntityManager entityManager,
                            Notifications notifications) {
        this.notifications = notifications;
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.entityManager = entityManager;
    }

    /** Returns the existing one-to-one conversation with the recipient, or creates it. */
    @Transactional
    public ConversationResponse startConversation(String email, StartConversationRequest request) {
        User me = findUser(email);

        if (request.getRecipientId() == null) {
            throw new IllegalArgumentException("recipientId is required");
        }
        if (request.getRecipientId().equals(me.getId())) {
            throw new IllegalArgumentException("You cannot start a conversation with yourself");
        }

        User recipient = userRepository.findById(request.getRecipientId())
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + request.getRecipientId()));
        if (!Boolean.TRUE.equals(recipient.getIsActive())) {
            throw new IllegalArgumentException("This user is not active");
        }

        Optional<Conversation> existing = conversationRepository
                .findSharedConversations(me.getId(), recipient.getId())
                .stream().findFirst();
        if (existing.isPresent()) {
            return toConversationResponse(existing.get(), me);
        }

        Conversation conversation = conversationRepository.saveAndFlush(new Conversation());
        entityManager.refresh(conversation); // load DB-generated created_at
        addParticipant(conversation, me);
        addParticipant(conversation, recipient);

        return toConversationResponse(conversation, me);
    }

    /** One page of the current user's conversations, most recent activity first. */
    @Transactional(readOnly = true)
    public PageView<ConversationResponse> getMyConversations(String email, Integer page, Integer size) {
        User me = findUser(email);
        return PageView.of(conversationRepository.findPageForUser(me.getId(), Paging.of(page, size)),
                list -> list.stream().map(c -> toConversationResponse(c, me)).toList());
    }

    /**
     * The newest messages of one conversation (oldest of them first), or with beforeId the ones just before
     * that message; hasOlder says whether there are more. Marks messages from the other user as read.
     */
    @Transactional
    public MessageSlice getMessages(String email, Integer conversationId, Integer beforeId, Integer size) {
        User me = findUser(email);
        Conversation conversation = findConversationForParticipant(conversationId, me);
        int wanted = Paging.size(size);

        messageRepository.markReadForRecipient(conversation.getId(), me.getId());
        entityManager.clear(); // bulk update bypasses the persistence context

        List<Message> newestFirst = messageRepository.findNewest(conversation.getId(), beforeId,
                org.springframework.data.domain.PageRequest.of(0, wanted + 1));
        boolean hasOlder = newestFirst.size() > wanted;
        List<MessageResponse> items = new java.util.ArrayList<>(newestFirst.stream().limit(wanted)
                .map(this::toMessageResponse).toList());
        java.util.Collections.reverse(items);
        return new MessageSlice(items, hasOlder);
    }

    /** Some messages of a conversation, oldest first, and whether older ones exist. */
    public record MessageSlice(List<MessageResponse> items, boolean hasOlder) {
    }

    @Transactional
    public MessageResponse sendMessage(String email, Integer conversationId, SendMessageRequest request) {
        User me = findUser(email);
        Conversation conversation = findConversationForParticipant(conversationId, me);

        String text = request.getMessageText() == null ? null : request.getMessageText().strip();
        String fileUrl = request.getFileUrl() == null ? null : request.getFileUrl().strip();
        if ((text == null || text.isEmpty()) && (fileUrl == null || fileUrl.isEmpty())) {
            throw new IllegalArgumentException("A message needs text or a file URL");
        }
        if (fileUrl != null && fileUrl.length() > 500) {
            throw new IllegalArgumentException("fileUrl must be at most 500 characters");
        }

        Message message = new Message();
        message.setConversation(conversation);
        message.setSender(me);
        message.setMessageText(text == null || text.isEmpty() ? null : text);
        message.setFileUrl(fileUrl == null || fileUrl.isEmpty() ? null : fileUrl);
        message.setIsRead(false);
        message = messageRepository.saveAndFlush(message);
        entityManager.refresh(message); // load DB-generated sent_at

        // At most one email per conversation per hour for each other participant; never the message itself.
        if (notifications.on()) {
            for (var p : participantRepository.findByConversationId(conversation.getId())) {
                if (!p.getUser().getId().equals(me.getId())) {
                    notifications.sendOncePer(p.getUser(), EmailKind.NEW_MESSAGE,
                            "New message from " + me.getFirstName() + " " + me.getLastName(),
                            me.getFirstName() + " " + me.getLastName() + " sent you a message in Student LMS.",
                            "/messages/" + conversation.getId(), "conversation:" + conversation.getId(), Duration.ofHours(1));
                }
            }
        }

        return toMessageResponse(message);
    }

    /** Finds people to message by name or email. Needs at least 2 characters; returns up to 20 users. */
    @Transactional(readOnly = true)
    public List<UserSummaryResponse> searchUsers(String email, String query) {
        User me = findUser(email);
        String q = query == null ? "" : query.strip();
        if (q.length() < 2) {
            throw new IllegalArgumentException("Search query must be at least 2 characters");
        }

        return userRepository.searchActiveUsers(q, me.getId(), PageRequest.of(0, 20)).stream()
                .map(u -> {
                    UserSummaryResponse r = new UserSummaryResponse();
                    r.setUserId(u.getId());
                    r.setFullName(u.getFirstName() + " " + u.getLastName());
                    r.setEmail(u.getEmail());
                    r.setRole(u.getRole().name());
                    return r;
                })
                .toList();
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
    }

    private Conversation findConversationForParticipant(Integer conversationId, User user) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Conversation not found: " + conversationId));
        if (!participantRepository.existsByConversationIdAndUserId(conversationId, user.getId())) {
            throw new SecurityException("You are not a participant of this conversation");
        }
        return conversation;
    }

    private void addParticipant(Conversation conversation, User user) {
        ConversationParticipant participant = new ConversationParticipant();
        participant.setConversation(conversation);
        participant.setUser(user);
        participantRepository.save(participant);
    }

    private ConversationResponse toConversationResponse(Conversation conversation, User me) {
        ConversationResponse response = new ConversationResponse();
        response.setConversationId(conversation.getId());
        response.setCreatedAt(conversation.getCreatedAt());

        participantRepository.findByConversationId(conversation.getId()).stream()
                .map(ConversationParticipant::getUser)
                .filter(u -> !u.getId().equals(me.getId()))
                .findFirst()
                .ifPresent(other -> {
                    response.setOtherUserId(other.getId());
                    response.setOtherUserName(other.getFirstName() + " " + other.getLastName());
                    response.setOtherUserRole(other.getRole().name());
                });

        messageRepository.findFirstByConversationIdOrderByIdDesc(conversation.getId())
                .ifPresent(last -> {
                    response.setLastMessage(last.getMessageText() != null ? last.getMessageText() : "[file]");
                    response.setLastMessageAt(last.getSentAt());
                });

        response.setUnreadCount(messageRepository
                .countByConversationIdAndSenderIdNotAndIsReadFalse(conversation.getId(), me.getId()));
        return response;
    }

    private MessageResponse toMessageResponse(Message message) {
        User sender = message.getSender();
        MessageResponse response = new MessageResponse();
        response.setMessageId(message.getId());
        response.setConversationId(message.getConversation().getId());
        response.setSenderId(sender.getId());
        response.setSenderName(sender.getFirstName() + " " + sender.getLastName());
        response.setMessageText(message.getMessageText());
        response.setFileUrl(message.getFileUrl());
        response.setSentAt(message.getSentAt());
        response.setIsRead(message.getIsRead());
        return response;
    }
}
