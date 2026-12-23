package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.FileRef;
import com.educationalproject.studentlms.entity.Material;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.StoredFile;
import com.educationalproject.studentlms.entity.StoredFileContent;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.StoredFileRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The files of handed-in work, course materials and exam papers. They are kept in the database: saved in the same
 * transaction as what they belong to, and part of every backup. Who may open one is in mayOpen.
 */
@Service
public class StoredFileService {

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

    private final StoredFileRepository files;
    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final StudentRepository studentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final EntityManager em;

    public StoredFileService(StoredFileRepository files, UserRepository userRepository,
                                 TeacherRepository teacherRepository,
                                 TeacherCourseSectionRepository teacherCourseSectionRepository,
                                 StudentRepository studentRepository, EnrollmentRepository enrollmentRepository,
                                 EntityManager em) {
        this.studentRepository = studentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.files = files;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.em = em;
    }

    /** The uploads with safe names, after checking their number, size and type. */
    static List<Upload> check(List<Upload> uploads) {
        if (uploads.size() > MAX_FILES) {
            throw new IllegalArgumentException("You can attach at most " + MAX_FILES + " files");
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

    /** Saves checked uploads in the caller's transaction; owner sets what each file belongs to. */
    void store(List<Upload> checked, Consumer<StoredFile> owner) {
        for (Upload u : checked) {
            StoredFile file = new StoredFile();
            owner.accept(file);
            file.setFileName(u.name());
            file.setSizeBytes(u.content().length);
            files.save(file);
            StoredFileContent content = new StoredFileContent();
            content.setFileId(file.getId());
            content.setContent(u.content());
            em.persist(content);
        }
    }

    /**
     * Takes files away from a material and adds others. It counts as a change of the material, so an edit that
     * started before it is refused (see Versions).
     */
    void change(Material material, Collection<Integer> removeIds, List<Upload> uploads) {
        List<Upload> checked = check(uploads);
        if (removeIds.isEmpty() && checked.isEmpty()) {
            return;
        }
        change(files.findByMaterialIdInOrderById(List.of(material.getId())), removeIds, checked, f -> f.setMaterial(material));
        em.flush();
        em.lock(material, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    /** The same for handed-in work, whose own change raises its version. Returns how many files it has then. */
    int change(Submission work, Collection<Integer> removeIds, List<Upload> uploads) {
        return change(files.findBySubmissionIdInOrderById(List.of(work.getId())), removeIds, check(uploads),
                f -> f.setSubmission(work));
    }

    private int change(List<StoredFile> attached, Collection<Integer> removeIds, List<Upload> checked, Consumer<StoredFile> owner) {
        Map<Integer, StoredFile> current = attached.stream()
                .collect(Collectors.toMap(StoredFile::getId, Function.identity()));
        for (Integer id : removeIds) {
            StoredFile file = current.remove(id);
            if (file == null) {
                throw new IllegalArgumentException("File not found: " + id);
            }
            files.delete(file);
        }
        if (current.size() + checked.size() > MAX_FILES) {
            throw new IllegalArgumentException("You can attach at most " + MAX_FILES + " files");
        }
        store(checked, owner);
        return current.size() + checked.size();
    }

    /** The files of each submission, in the order they were added. */
    Map<Integer, List<FileRef>> ofSubmissions(Collection<Integer> ids) {
        return ids.isEmpty() ? Map.of() : refs(files.findBySubmissionIdInOrderById(ids), f -> f.getSubmission().getId());
    }

    Map<Integer, List<FileRef>> ofMaterials(Collection<Integer> ids) {
        return ids.isEmpty() ? Map.of() : refs(files.findByMaterialIdInOrderById(ids), f -> f.getMaterial().getId());
    }

    Map<Integer, List<FileRef>> ofExams(Collection<Integer> ids) {
        return ids.isEmpty() ? Map.of() : refs(files.findByExamIdInOrderById(ids), f -> f.getExam().getId());
    }

    private static Map<Integer, List<FileRef>> refs(List<StoredFile> found, Function<StoredFile, Integer> owner) {
        return found.stream().collect(Collectors.groupingBy(owner,
                Collectors.mapping(f -> new FileRef(f.getId(), f.getFileName(), f.getSizeBytes()), Collectors.toList())));
    }

    /** One file, for those who may open it (403 for anyone else). */
    @Transactional(readOnly = true)
    public Download download(String email, Integer fileId) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        StoredFile file = files.findById(fileId)
                .orElseThrow(() -> new IllegalArgumentException("File not found: " + fileId));
        if (!mayOpen(user, file)) {
            throw new SecurityException("You cannot open this file");
        }
        return new Download(file.getFileName(), em.find(StoredFileContent.class, fileId).getContent());
    }

    /**
     * Handed-in work: the student and the section's teachers. A material: the section's teachers and students, as in
     * the list of materials. An exam paper: the teacher who sent it and the admins who review it, never a student.
     */
    private boolean mayOpen(User user, StoredFile file) {
        if (file.getExam() != null) {
            return user.getRole() == User.Role.ADMIN || file.getExam().getTeacher().getUser().getId().equals(user.getId());
        }
        if (file.getMaterial() != null) {
            Integer sectionId = file.getMaterial().getCourseSection().getId();
            return teaches(user, sectionId) || user.getRole() == User.Role.STUDENT
                    && studentRepository.findByUserId(user.getId())
                    .map(s -> enrollmentRepository.existsByStudentIdAndCourseSectionId(s.getId(), sectionId)).orElse(false);
        }
        Submission work = file.getSubmission();
        return work.getStudent().getUser().getId().equals(user.getId())
                || teaches(user, work.getAssessment().getCourseSection().getId());
    }

    private boolean teaches(User user, Integer sectionId) {
        return user.getRole() == User.Role.TEACHER && teacherRepository.findByUserId(user.getId())
                .map(t -> teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(t.getId(), sectionId))
                .orElse(false);
    }
}
