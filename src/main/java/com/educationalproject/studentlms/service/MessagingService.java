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
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.stream.Collectors;
import com.educationalproject.studentlms.dto.TaskLinkView;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.MessageReport;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.repository.MessageReportRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import org.springframework.beans.factory.annotation.Value;

@Service
public class MessagingService {

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final EntityManager entityManager;
    private final Notifications notifications;
    private final MessageFilter filter;
    private final MessageReportRepository reports;
    private final StudentRepository students;
    private final TeacherRepository teachers;
    private final Clock clock;
    private final int editMinutes;

    public MessagingService(ConversationRepository conversationRepository,
                            ConversationParticipantRepository participantRepository,
                            MessageRepository messageRepository,
                            UserRepository userRepository,
                            EntityManager entityManager,
                            Notifications notifications,
                            MessageFilter filter,
                            MessageReportRepository reports,
                            StudentRepository students,
                            TeacherRepository teachers,
                            Clock clock,
                            @Value("${app.messages.edit-minutes:15}") int editMinutes) {
        this.notifications = notifications;
        this.filter = filter;
        this.reports = reports;
        this.students = students;
        this.teachers = teachers;
        this.clock = clock;
        this.editMinutes = editMinutes;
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

    public record Unread(long count) {
    }

    /** How many messages the current user has not read yet. */
    @Transactional(readOnly = true)
    public Unread unread(String email) {
        return new Unread(messageRepository.countUnread(findUser(email).getId()));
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
                .map(m -> toMessageResponse(m, me)).toList());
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
        // Nobody would read it.
        if (participantRepository.findByConversationId(conversationId).stream().map(ConversationParticipant::getUser)
                .anyMatch(u -> !u.getId().equals(me.getId()) && Boolean.FALSE.equals(u.getIsActive()))) {
            throw new IllegalArgumentException("This user is not active");
        }

        String text = request.getMessageText() == null ? null : request.getMessageText().strip();
        String fileUrl = com.educationalproject.studentlms.util.InputValidation.optionalLink(request.getFileUrl(), "fileUrl");
        if ((text == null || text.isEmpty()) && fileUrl == null && request.getAssessmentId() == null) {
            throw new IllegalArgumentException("A message needs text, a file URL or a task");
        }
        if (text != null && text.length() > MAX_TEXT) {
            throw new IllegalArgumentException("A message can be at most " + MAX_TEXT + " characters");
        }
        filter.check(text);
        TaskTarget target = null;
        if (request.getAssessmentId() != null) {
            target = linkable(me, conversation).get(request.getAssessmentId());
            if (target == null) {
                throw new IllegalArgumentException("You can only link a task of a course you share with the other person:"
                        + " a student with the course's teacher, or a teacher with a student of the course");
            }
        }

        Message message = new Message();
        message.setConversation(conversation);
        message.setSender(me);
        message.setMessageText(text == null || text.isEmpty() ? null : text);
        message.setFileUrl(fileUrl);
        message.setIsRead(false);
        if (target != null) {
            message.setAssessment(target.assessment());
            message.setLinkedStudent(target.student());
        }
        message = messageRepository.saveAndFlush(message);
        entityManager.refresh(message); // load DB-generated sent_at

        // At most one email per conversation per hour for each other participant; never the message itself.
        if (notifications.emailOn()) {
            for (var p : participantRepository.findByConversationId(conversation.getId())) {
                if (!p.getUser().getId().equals(me.getId())) {
                    notifications.sendOncePer(p.getUser(), EmailKind.NEW_MESSAGE,
                            "New message from " + me.getFirstName() + " " + me.getLastName(),
                            me.getFirstName() + " " + me.getLastName() + " sent you a message in Student LMS.",
                            "/messages/" + conversation.getId(), "conversation:" + conversation.getId(), Duration.ofHours(1));
                }
            }
        }

        return toMessageResponse(message, me);
    }

    private static final int MAX_TEXT = 5000;

    /** Changes the text of your own message, within the edit window. The other person sees it as edited. */
    @Transactional
    public MessageResponse editMessage(String email, Integer messageId, String newText) {
        User me = findUser(email);
        Message m = ownMessageInWindow(messageId, me, "edit");
        String text = newText == null ? "" : newText.strip();
        if (text.isEmpty() && m.getFileUrl() == null && m.getAssessment() == null) {
            throw new IllegalArgumentException("The message cannot be empty; delete it instead");
        }
        if (text.length() > MAX_TEXT) {
            throw new IllegalArgumentException("A message can be at most " + MAX_TEXT + " characters");
        }
        filter.check(text);
        if (!text.equals(m.getMessageText() == null ? "" : m.getMessageText())) {
            m.setMessageText(text.isEmpty() ? null : text);
            m.setEditedAt(LocalDateTime.now(clock));
        }
        return toMessageResponse(m, me);
    }

    /** Deletes your own message, within the edit window: the other person sees "Message deleted". */
    @Transactional
    public MessageResponse deleteMessage(String email, Integer messageId) {
        User me = findUser(email);
        Message m = ownMessageInWindow(messageId, me, "delete");
        clear(m);
        m.setDeletedAt(LocalDateTime.now(clock));
        return toMessageResponse(m, me);
    }

    /** Reports someone else's message in one of your conversations to the admins. */
    @Transactional
    public MessageResponse reportMessage(String email, Integer messageId, String reason) {
        User me = findUser(email);
        Message m = messageRepository.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Message not found: " + messageId));
        findConversationForParticipant(m.getConversation().getId(), me);
        if (m.getSender().getId().equals(me.getId())) {
            throw new IllegalArgumentException("You cannot report your own message; delete it instead");
        }
        if (m.getDeletedAt() != null) {
            throw new IllegalStateException("This message has already been deleted");
        }
        String why = reason == null ? null : reason.strip();
        if (why != null && why.length() > 300) {
            throw new IllegalArgumentException("The reason can be at most 300 characters");
        }
        if (!reports.existsByMessageIdAndReportedById(messageId, me.getId())) {
            MessageReport r = new MessageReport();
            r.setMessage(m);
            r.setReportedBy(me);
            r.setReason(why == null || why.isEmpty() ? null : why);
            r.setCreatedAt(LocalDateTime.now(clock));
            r.setReportedText(m.getMessageText());
            r.setReportedLink(m.getFileUrl());
            reports.save(r);
            // Not who or what: the admin reads that on the page. Once per message, however many people report it.
            notifications.sendToStaff(EmailKind.MESSAGE_REPORTED, "A message was reported",
                    "Someone reported a message. Please read it and decide what to do.", "/admin/messages",
                    "report:" + messageId, null);
        }
        return toMessageResponse(m, me);
    }

    /** Takes the content off a message; it stays as a placeholder so the conversation still reads in order. */
    static void clear(Message m) {
        m.setMessageText(null);
        m.setFileUrl(null);
        m.setAssessment(null);
        m.setLinkedStudent(null);
    }

    private Message ownMessageInWindow(Integer messageId, User me, String what) {
        Message m = messageRepository.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("Message not found: " + messageId));
        if (!m.getSender().getId().equals(me.getId())) {
            throw new SecurityException("You can only " + what + " your own messages");
        }
        if (m.getDeletedAt() != null) {
            throw new IllegalStateException("This message has already been deleted");
        }
        if (editableUntil(m, me) == null) {
            throw new IllegalStateException("A message can only be changed or deleted within " + editMinutes
                    + " minutes of sending it");
        }
        return m;
    }

    private LocalDateTime editableUntil(Message m, User viewer) {
        if (!m.getSender().getId().equals(viewer.getId()) || m.getDeletedAt() != null || m.getSentAt() == null) {
            return null;
        }
        LocalDateTime until = m.getSentAt().plusMinutes(editMinutes);
        return LocalDateTime.now(clock).isBefore(until) ? until : null;
    }

    // ---------- tasks linked in messages ----------

    /** An assessment you may link in this conversation, and the student whose work it is about. */
    private record TaskTarget(Assessment assessment, Student student) {
    }

    /**
     * The assessments you may link in this conversation: a student writing to a teacher, those of the courses
     * the teacher teaches them in; a teacher writing to a student, the same the other way round. Newest due first.
     */
    @Transactional(readOnly = true)
    public List<TaskLinkView> linkableTasks(String email, Integer conversationId) {
        User me = findUser(email);
        Conversation conversation = findConversationForParticipant(conversationId, me);
        return linkable(me, conversation).values().stream()
                .sorted(Comparator.comparing((TaskTarget t) -> t.assessment().getDueDate(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(t -> taskView(t.assessment(), t.student(), me))
                .toList();
    }

    private Map<Integer, TaskTarget> linkable(User me, Conversation conversation) {
        User other = participantRepository.findByConversationId(conversation.getId()).stream()
                .map(ConversationParticipant::getUser).filter(u -> !u.getId().equals(me.getId()))
                .findFirst().orElse(null);
        if (other == null) {
            return Map.of();
        }
        Student student;
        Teacher teacher;
        if (me.getRole() == User.Role.STUDENT && other.getRole() == User.Role.TEACHER) {
            student = students.findByUserId(me.getId()).orElse(null);
            teacher = teachers.findByUserId(other.getId()).orElse(null);
        } else if (me.getRole() == User.Role.TEACHER && other.getRole() == User.Role.STUDENT) {
            student = students.findByUserId(other.getId()).orElse(null);
            teacher = teachers.findByUserId(me.getId()).orElse(null);
        } else {
            return Map.of();
        }
        if (student == null || teacher == null) {
            return Map.of();
        }
        List<Assessment> list = entityManager.createQuery("""
                        select a from Assessment a join fetch a.courseSection cs join fetch cs.course
                        where exists (select 1 from Enrollment e where e.courseSection = cs and e.student.id = :student
                                      and e.status = 'ACTIVE')
                          and exists (select 1 from TeacherCourseSection t where t.courseSection = cs and t.teacher.id = :teacher)
                        """, Assessment.class)
                .setParameter("student", student.getId()).setParameter("teacher", teacher.getId())
                .getResultList();
        Student s = student;
        return list.stream().collect(Collectors.toMap(Assessment::getId, a -> new TaskTarget(a, s), (x, y) -> x,
                java.util.LinkedHashMap::new));
    }

    /** The linked assessment as the viewer sees it, with where it opens for them. */
    private TaskLinkView taskView(Assessment a, Student student, User viewer) {
        var cs = a.getCourseSection();
        Submission sub = student == null ? null : entityManager.createQuery(
                        "select s from Submission s where s.assessment.id = :a and s.student.id = :st", Submission.class)
                .setParameter("a", a.getId()).setParameter("st", student.getId())
                .getResultStream().findFirst().orElse(null);
        String path = null;
        if (viewer.getRole() == User.Role.TEACHER) {
            Teacher t = teachers.findByUserId(viewer.getId()).orElse(null);
            boolean teaches = t != null && entityManager.createQuery(
                            "select count(t) from TeacherCourseSection t where t.teacher.id = :t and t.courseSection.id = :cs",
                            Long.class)
                    .setParameter("t", t.getId()).setParameter("cs", cs.getId()).getSingleResult() > 0;
            if (teaches) {
                path = "/grading/" + a.getId() + (student == null ? "" : "?student=" + student.getId());
            }
        } else if (viewer.getRole() == User.Role.STUDENT && student != null
                && student.getUser().getId().equals(viewer.getId())) {
            path = "/courses/" + cs.getId() + "?assessment=" + a.getId();
        }
        return new TaskLinkView(a.getId(), a.getTitle(), a.getType() == null ? null : a.getType().name(), cs.getId(),
                cs.getCourse().getCourseCode(), cs.getSectionCode(), a.getDueDate(),
                student == null ? null : student.getId(),
                student == null ? null : student.getUser().getFirstName() + " " + student.getUser().getLastName(),
                sub == null ? null : sub.getStatus(), sub == null ? null : sub.getSubmittedAt(), path);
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
                    response.setLastMessage(preview(last));
                    response.setLastMessageAt(last.getSentAt());
                });

        response.setUnreadCount(messageRepository
                .countByConversationIdAndSenderIdNotAndIsReadFalse(conversation.getId(), me.getId()));
        return response;
    }

    private static String preview(Message m) {
        if (m.getDeletedAt() != null) {
            return m.getRemovedBy() != null ? "Message removed by an administrator" : "Message deleted";
        }
        if (m.getMessageText() != null) {
            return m.getMessageText();
        }
        if (m.getAssessment() != null) {
            return "[task] " + m.getAssessment().getTitle();
        }
        return "[file]";
    }

    private MessageResponse toMessageResponse(Message message, User viewer) {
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
        response.setEditedAt(message.getEditedAt());
        response.setDeleted(message.getDeletedAt() != null);
        response.setRemovedByAdmin(message.getRemovedBy() != null);
        response.setEditableUntil(editableUntil(message, viewer));
        response.setReportedByMe(!sender.getId().equals(viewer.getId())
                && reports.existsByMessageIdAndReportedById(message.getId(), viewer.getId()));
        if (message.getAssessment() != null) {
            response.setTask(taskView(message.getAssessment(), message.getLinkedStudent(), viewer));
        }
        return response;
    }
}
