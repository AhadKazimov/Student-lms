package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.FileRef;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.SubmissionFile;
import com.educationalproject.studentlms.entity.SubmissionFileContent;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.SubmissionFileRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The files students hand in with their work. They are kept in the database: saved in the same transaction as the
 * submission, and part of every backup. Only the student and the teachers of the section can read them.
 */
@Service
public class SubmissionFileService {

    public static final int MAX_FILES = 5;
    public static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final int MAX_NAME = 200;

    /** Documents, pictures, archives and source code; nothing that runs with a double click. The web app has the same list. */
    static final Set<String> TYPES = Set.of(
            "pdf", "doc", "docx", "odt", "rtf", "txt", "md", "tex",
            "xls", "xlsx", "ods", "csv", "ppt", "pptx", "odp",
            "jpg", "jpeg", "png", "gif", "webp", "heic",
            "zip", "java", "py", "ipynb", "c", "h", "cpp", "cs", "sql", "json", "xml");

    /** A file as it arrived. */
    public record Upload(String name, byte[] content) {
    }

    public record Download(String name, byte[] content) {
    }

    private final SubmissionFileRepository files;
    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final EntityManager em;

    public SubmissionFileService(SubmissionFileRepository files, UserRepository userRepository,
                                 TeacherRepository teacherRepository,
                                 TeacherCourseSectionRepository teacherCourseSectionRepository, EntityManager em) {
        this.files = files;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.em = em;
    }

    /** The uploads with safe names, after checking their number, size and type. */
    static List<Upload> check(List<Upload> uploads) {
        if (uploads.size() > MAX_FILES) {
            throw new IllegalArgumentException("You can hand in at most " + MAX_FILES + " files");
        }
        return uploads.stream().map(u -> {
            String name = safeName(u.name());
            int dot = name.lastIndexOf('.');
            if (dot < 1 || !TYPES.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Files of this type are not accepted: " + name);
            }
            if (u.content().length == 0) {
                throw new IllegalArgumentException("The file is empty: " + name);
            }
            if (u.content().length > MAX_BYTES) {
                throw new IllegalArgumentException("The file is larger than 10 MB: " + name);
            }
            return new Upload(name, u.content());
        }).toList();
    }

    /** The name without folders, control or text-direction characters; a long one keeps its extension. */
    private static String safeName(String original) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cc}\\p{Cf}]", "").strip();
        if (name.length() <= MAX_NAME) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String extension = dot > 0 && name.length() - dot <= 10 ? name.substring(dot) : "";
        return name.substring(0, MAX_NAME - extension.length()) + extension;
    }

    /** Saves checked uploads with their submission, in its transaction. */
    void store(Submission submission, List<Upload> checked) {
        for (Upload u : checked) {
            SubmissionFile file = new SubmissionFile();
            file.setSubmission(submission);
            file.setFileName(u.name());
            file.setSizeBytes(u.content().length);
            files.save(file);
            SubmissionFileContent content = new SubmissionFileContent();
            content.setFileId(file.getId());
            content.setContent(u.content());
            em.persist(content);
        }
    }

    /** The files of each submission, in the order they were handed in. */
    Map<Integer, List<FileRef>> of(Collection<Integer> submissionIds) {
        if (submissionIds.isEmpty()) {
            return Map.of();
        }
        return files.findBySubmissionIdInOrderById(submissionIds).stream()
                .collect(Collectors.groupingBy(f -> f.getSubmission().getId(),
                        Collectors.mapping(f -> new FileRef(f.getId(), f.getFileName(), f.getSizeBytes()), Collectors.toList())));
    }

    /** One file, for the student who handed it in or a teacher of the section (403 for anyone else). */
    @Transactional(readOnly = true)
    public Download download(String email, Integer fileId) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        SubmissionFile file = files.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException("File not found: " + fileId));
        Submission submission = file.getSubmission();
        boolean allowed = switch (user.getRole()) {
            case STUDENT -> submission.getStudent().getUser().getId().equals(user.getId());
            case TEACHER -> teacherRepository.findByUserId(user.getId())
                    .map(t -> teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(
                            t.getId(), submission.getAssessment().getCourseSection().getId()))
                    .orElse(false);
            default -> false;
        };
        if (!allowed) {
            throw new SecurityException("You cannot open this file");
        }
        return new Download(file.getFileName(), em.find(SubmissionFileContent.class, fileId).getContent());
    }
}
