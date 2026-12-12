package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.AuditEntry;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AuditEntryRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Writes the audit log. Must be called inside the transaction of the change it records
 * (Propagation.MANDATORY), so the change and its entry are saved together or not at all.
 * The actor is whoever is logged in for the current request.
 */
@Service
public class AuditService {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final AuditEntryRepository repository;
    private final UserRepository userRepository;
    private final Clock clock;

    public AuditService(AuditEntryRepository repository, UserRepository userRepository, Clock clock) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    /** Starts an entry: what happened, and to which record. */
    public static Event event(String action, String entityType, Integer entityId) {
        return new Event(action, entityType, entityId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Event e) {
        AuditEntry a = new AuditEntry();
        a.setCreatedAt(LocalDateTime.now(clock));
        a.setAction(e.action);
        a.setEntityType(e.entityType);
        a.setEntityId(e.entityId);
        a.setCourseSectionId(e.sectionId);
        a.setSubjectUserId(e.subjectUserId);
        a.setReason(e.reason);
        a.setDetails(e.details.isEmpty() ? null : JSON.writeValueAsString(e.details));

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
            a.setActorEmail(auth.getName());
            userRepository.findByEmail(auth.getName()).ifPresent(u -> {
                a.setActorUserId(u.getId());
                a.setActorRole(u.getRole().name());
            });
        }
        repository.save(a);
    }

    /** "key", value, "key", value... as an ordered map that allows nulls (Map.of does not). */
    public static Map<String, Object> values(Object... keysAndValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keysAndValues.length; i += 2) {
            m.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return m;
    }

    /** True if any value differs between the two maps. */
    public static boolean differs(Map<String, Object> before, Map<String, Object> after) {
        for (String k : after.keySet()) {
            if (!same(before.get(k), after.get(k))) return true;
        }
        return false;
    }

    /** Equal, also for numbers written differently (87 and 87.00). */
    private static boolean same(Object a, Object b) {
        if (a instanceof java.math.BigDecimal x && b instanceof java.math.BigDecimal y) return x.compareTo(y) == 0;
        return Objects.equals(a, b);
    }

    /** One entry, built fluently. */
    public static final class Event {
        private final String action;
        private final String entityType;
        private final Integer entityId;
        private Integer sectionId;
        private Integer subjectUserId;
        private String reason;
        private final Map<String, Object> details = new LinkedHashMap<>();

        private Event(String action, String entityType, Integer entityId) {
            this.action = action;
            this.entityType = entityType;
            this.entityId = entityId;
        }

        public Event section(Integer courseSectionId) { this.sectionId = courseSectionId; return this; }

        /** The user the change is about (a student graded, an account deactivated). */
        public Event subject(User user) { this.subjectUserId = user == null ? null : user.getId(); return this; }

        /** The student the change is about; null-safe. */
        public Event student(com.educationalproject.studentlms.entity.Student student) {
            return subject(student == null ? null : student.getUser());
        }

        /** The teacher the change is about; null-safe. */
        public Event teacher(com.educationalproject.studentlms.entity.Teacher teacher) {
            return subject(teacher == null ? null : teacher.getUser());
        }

        public Event reason(String reason) { this.reason = reason; return this; }

        public Event before(Map<String, Object> values) { details.put("before", values); return this; }

        public Event after(Map<String, Object> values) { details.put("after", values); return this; }

        /** Any other fact worth keeping. */
        public Event with(String key, Object value) { details.put(key, value); return this; }

        public String action() { return action; }
        public String entityType() { return entityType; }
        public Integer entityId() { return entityId; }
        public Integer sectionId() { return sectionId; }
        public Integer subjectUserId() { return subjectUserId; }
        public Map<String, Object> details() { return details; }
    }
}
