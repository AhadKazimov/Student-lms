package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AuditViews.AuditPage;
import com.educationalproject.studentlms.dto.AuditViews.AuditView;
import com.educationalproject.studentlms.entity.AuditEntry;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AuditEntryRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.RequestParsing;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Reads the audit log for the admin. There is deliberately no way to edit or delete entries. */
@Service
public class AuditQueryService {

    public static final int DEFAULT_SIZE = 50;
    public static final int MAX_SIZE = 200;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final AuditEntryRepository repository;
    private final UserRepository userRepository;
    private final CourseSectionRepository courseSectionRepository;

    public AuditQueryService(AuditEntryRepository repository, UserRepository userRepository,
                             CourseSectionRepository courseSectionRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.courseSectionRepository = courseSectionRepository;
    }

    /** from and to are dates (2026-12-31), both included. Every filter is optional. */
    @Transactional(readOnly = true)
    public AuditPage search(Integer sectionId, Integer userId, String action, String from, String to,
                            Integer page, Integer size) {
        LocalDate fromDate = from == null || from.isBlank() ? null : RequestParsing.parseDate(from, "from");
        LocalDate toDate = to == null || to.isBlank() ? null : RequestParsing.parseDate(to, "to");
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new IllegalArgumentException("to must not be before from");
        }
        int p = page == null ? 0 : page;
        int s = size == null ? DEFAULT_SIZE : size;
        if (p < 0) throw new IllegalArgumentException("page must be 0 or more");
        if (s < 1 || s > MAX_SIZE) throw new IllegalArgumentException("size must be between 1 and " + MAX_SIZE);
        String act = action == null || action.isBlank() ? null : action.trim().toUpperCase();

        Page<AuditEntry> result = repository.search(sectionId, userId, act,
                fromDate == null ? null : fromDate.atStartOfDay(),
                toDate == null ? null : toDate.plusDays(1).atStartOfDay(),
                PageRequest.of(p, s));

        Map<Integer, User> users = userRepository.findAllById(result.stream()
                        .map(AuditEntry::getSubjectUserId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Integer, CourseSection> sections = courseSectionRepository.findAllById(result.stream()
                        .map(AuditEntry::getCourseSectionId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(CourseSection::getId, Function.identity()));

        return new AuditPage(result.stream().map(a -> toView(a, users, sections)).toList(),
                p, s, result.getTotalElements());
    }

    private static AuditView toView(AuditEntry a, Map<Integer, User> users, Map<Integer, CourseSection> sections) {
        User subject = a.getSubjectUserId() == null ? null : users.get(a.getSubjectUserId());
        CourseSection section = a.getCourseSectionId() == null ? null : sections.get(a.getCourseSectionId());
        return new AuditView(a.getId(), a.getCreatedAt(), a.getActorUserId(), a.getActorEmail(), a.getActorRole(),
                a.getAction(), a.getEntityType(), a.getEntityId(),
                a.getCourseSectionId(), section == null ? null : label(section),
                a.getSubjectUserId(), subject == null ? null : subject.getFirstName() + " " + subject.getLastName(),
                parse(a.getDetails()), a.getReason());
    }

    private static String label(CourseSection s) {
        String code = (s.getCourse() == null ? "" : s.getCourse().getCourseCode() + "-") + s.getSectionCode();
        return s.getSemester() == null ? code : code + " (" + s.getSemester().getName() + ")";
    }

    private static JsonNode parse(String details) {
        if (details == null) return null;
        try {
            return JSON.readTree(details);
        } catch (RuntimeException e) {
            return JSON.getNodeFactory().stringNode(details);
        }
    }
}
