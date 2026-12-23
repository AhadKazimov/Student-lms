package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.CourseRequest;
import com.educationalproject.studentlms.dto.CourseSectionRequest;
import com.educationalproject.studentlms.dto.ImportViews.ImportReport;
import com.educationalproject.studentlms.dto.ImportViews.ImportResult;
import com.educationalproject.studentlms.dto.ImportViews.ImportedAccount;
import com.educationalproject.studentlms.dto.ImportViews.RowProblem;
import com.educationalproject.studentlms.dto.RegisterStudentRequest;
import com.educationalproject.studentlms.dto.RegisterTeacherRequest;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.util.CsvTable;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static com.educationalproject.studentlms.service.AuditService.event;

/**
 * Bulk import from CSV (admin), in two steps. The check runs every row through the same rules as creating it on
 * its own, inside a transaction that is always rolled back, so nothing is saved but every problem is found (also
 * against rows earlier in the same file). The import then saves all rows in one transaction: all or nothing.
 * Rows name related records by their codes or names, never by database ids.
 */
@Service
public class ImportService {

    /** What can be imported, with its columns (required ones first) and an example row for the template. */
    public enum Kind {
        STUDENTS(List.of("firstName", "lastName", "email", "universityNumber", "specialization", "admissionYear"),
                List.of(), List.of("Aysel", "Mammadova", "aysel.mammadova@uni.edu", "2026-0101", "Software Engineering", "2026")),
        TEACHERS(List.of("firstName", "lastName", "email", "department"),
                List.of("specialization", "academicTitle", "officeNumber"),
                List.of("Rauf", "Aliyev", "rauf.aliyev@uni.edu", "CS", "Software Engineering", "Associate Professor", "B-204")),
        COURSES(List.of("courseCode", "courseName", "department", "credits"), List.of("description"),
                List.of("CS201", "Data Structures", "CS", "6", "Lists, trees and graphs")),
        SECTIONS(List.of("courseCode", "semester", "sectionCode"), List.of("capacity"),
                List.of("CS201", "Fall 2026", "A", "30"));

        final List<String> required;
        final List<String> optional;
        final List<String> example;

        Kind(List<String> required, List<String> optional, List<String> example) {
            this.required = required;
            this.optional = optional;
            this.example = example;
        }

        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }

        public List<String> columns() {
            List<String> all = new ArrayList<>(required);
            all.addAll(optional);
            return all;
        }

        /** A template to fill in: the header and one example row. */
        public String template() {
            return String.join(",", columns()) + "\r\n" + String.join(",", example.stream().map(Kind::quote).toList()) + "\r\n";
        }

        private static String quote(String v) {
            return v.contains(",") || v.contains("\"") ? "\"" + v.replace("\"", "\"\"") + "\"" : v;
        }
    }

    private final StudentService students;
    private final TeacherService teachers;
    private final AdminAcademicService academic;
    private final AccountService accounts;
    private final AuditService audit;
    private final EntityManager em;
    private final TransactionTemplate rolledBack;

    public ImportService(StudentService students, TeacherService teachers, AdminAcademicService academic,
                         AccountService accounts, AuditService audit, EntityManager em,
                         PlatformTransactionManager transactions) {
        this.students = students;
        this.teachers = teachers;
        this.academic = academic;
        this.accounts = accounts;
        this.audit = audit;
        this.em = em;
        // Always its own transaction, always rolled back: the check can never save anything.
        this.rolledBack = new TransactionTemplate(transactions);
        this.rolledBack.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Step 1: checks the file and every row. Nothing is saved. */
    public ImportReport check(Kind kind, String fileName, byte[] bytes) {
        CsvTable table;
        try {
            table = readTable(kind, bytes);
        } catch (IllegalArgumentException e) {
            return new ImportReport(kind.label(), fileName, 0, 0, List.of(e.getMessage()), List.of(), false);
        }
        List<RowProblem> problems = rolledBack.execute(status -> {
            try {
                return checkRows(kind, table);
            } finally {
                status.setRollbackOnly();
            }
        });
        Set<Long> bad = new LinkedHashSet<>();
        problems.forEach(p -> bad.add(p.row()));
        int rows = table.rows().size();
        return new ImportReport(kind.label(), fileName, rows, rows - bad.size(), List.of(), problems,
                rows > 0 && problems.isEmpty());
    }

    /** Step 2: saves every row, or (on any problem) nothing. New accounts get one-time codes, returned once. */
    @Transactional
    public ImportResult importAll(Kind kind, String fileName, byte[] bytes) {
        return importAll(kind, fileName, bytes, false);
    }

    /** As importAll; with emailCodes, each new account's code is also queued as an email to its user. */
    @Transactional
    public ImportResult importAll(Kind kind, String fileName, byte[] bytes, boolean emailCodes) {
        CsvTable table = readTable(kind, bytes);
        if (table.rows().isEmpty()) {
            throw new IllegalArgumentException("The file has no rows to import.");
        }
        Map<Long, String> duplicates = duplicatesWithinFile(kind, table);
        List<User> users = new ArrayList<>();
        int done = 0;
        for (CsvTable.Row row : table.rows()) {
            if (duplicates.containsKey(row.number())) {
                throw refused(row.number(), duplicates.get(row.number()));
            }
            try {
                User user = create(kind, row);
                saved(++done);
                if (user != null) {
                    users.add(user);
                }
            } catch (RuntimeException e) {
                throw refused(row.number(), messageOf(e));
            }
        }
        List<ImportedAccount> issued = new ArrayList<>();
        var codes = accounts.issueCodes(users, emailCodes);
        for (int i = 0; i < users.size(); i++) {
            User u = users.get(i);
            issued.add(new ImportedAccount(u.getFirstName(), u.getLastName(), u.getEmail(), u.getUniversityNumber(),
                    codes.get(i).code(), codes.get(i).expiresAt()));
        }
        audit.record(event("IMPORT", "import", null)
                .with("kind", kind.label()).with("fileName", fileName).with("rows", table.rows().size()));
        int emailed = (int) codes.stream().filter(c -> c.emailed()).count();
        return new ImportResult(kind.label(), fileName, table.rows().size(), issued, emailed);
    }

    private static IllegalArgumentException refused(long row, String message) {
        return new IllegalArgumentException("Row " + row + ": " + message + " Nothing was imported; check the file again.");
    }

    // ---------- reading and checking ----------

    private static CsvTable readTable(Kind kind, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Choose a CSV file to upload.");
        }
        CsvTable table = CsvTable.read(bytes);
        Set<String> known = kind.columns().stream().map(CsvTable::key).collect(java.util.stream.Collectors.toSet());
        List<String> problems = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String h : table.header()) {
            String k = CsvTable.key(h);
            if (k.isEmpty()) {
                problems.add("A column has no name in the header row.");
            } else if (!known.contains(k)) {
                problems.add("Unknown column \"" + h.trim() + "\". The columns are: " + String.join(", ", kind.columns()) + ".");
            } else if (!seen.add(k)) {
                problems.add("Column \"" + h.trim() + "\" appears twice.");
            }
        }
        for (String c : kind.required) {
            if (!seen.contains(CsvTable.key(c))) {
                problems.add("Missing column \"" + c + "\".");
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join(" ", problems));
        }
        return table;
    }

    private List<RowProblem> checkRows(Kind kind, CsvTable table) {
        Map<Long, String> duplicates = duplicatesWithinFile(kind, table);
        List<RowProblem> problems = new ArrayList<>();
        int done = 0;
        for (CsvTable.Row row : table.rows()) {
            if (duplicates.containsKey(row.number())) {
                problems.add(new RowProblem(row.number(), duplicates.get(row.number())));
                continue;
            }
            try {
                create(kind, row);
                saved(++done); // a database refusal belongs to this row
            } catch (DataAccessException | PersistenceException e) {
                // The database refused the row; the session cannot be trusted after that, so stop here.
                problems.add(new RowProblem(row.number(), messageOf(e) + " (Checking stopped at this row.)"));
                break;
            } catch (RuntimeException e) {
                problems.add(new RowProblem(row.number(), messageOf(e)));
            }
        }
        return problems;
    }

    /**
     * Writes the row, and now and then forgets the rows already written: every write looks through all remembered
     * records for changes, so remembering them all makes a large file take minutes.
     */
    private void saved(int done) {
        em.flush();
        if (done % 50 == 0) {
            em.clear();
        }
    }

    /** Rows that repeat an earlier row's email, university number, course code or section. */
    private static Map<Long, String> duplicatesWithinFile(Kind kind, CsvTable table) {
        Map<String, List<Function<CsvTable.Row, String>>> keys = switch (kind) {
            case STUDENTS -> Map.of("email", List.of(r -> lower(r.get("email"))),
                    "university number", List.of(r -> lower(r.get("universityNumber"))));
            case TEACHERS -> Map.of("email", List.of(r -> lower(r.get("email"))));
            case COURSES -> Map.of("course code", List.of(r -> lower(r.get("courseCode"))));
            case SECTIONS -> Map.of("section", List.of(r -> lower(r.get("courseCode")), r -> lower(r.get("semester")),
                    r -> lower(r.get("sectionCode"))));
        };
        Map<Long, String> found = new HashMap<>();
        keys.forEach((what, parts) -> {
            Map<String, Long> first = new HashMap<>();
            for (CsvTable.Row row : table.rows()) {
                List<String> values = parts.stream().map(p -> p.apply(row)).toList();
                if (values.contains(null)) {
                    continue; // a missing value is reported by the row's own check
                }
                Long earlier = first.putIfAbsent(String.join("\u0000", values), row.number());
                if (earlier != null) {
                    found.putIfAbsent(row.number(), "Same " + what + " as row " + earlier + ".");
                }
            }
        });
        return found;
    }

    /** Creates one row through the usual service; returns the new account for students and teachers. */
    private User create(Kind kind, CsvTable.Row row) {
        switch (kind) {
            case STUDENTS -> {
                RegisterStudentRequest r = new RegisterStudentRequest();
                r.setFirstName(row.get("firstName"));
                r.setLastName(row.get("lastName"));
                r.setEmail(row.get("email"));
                r.setUniversityNumber(row.get("universityNumber"));
                r.setSpecializationId(specialization(required(row, "specialization")).getId());
                r.setAdmissionYear(whole(required(row, "admissionYear"), "admissionYear"));
                return students.createStudent(r).getUser();
            }
            case TEACHERS -> {
                RegisterTeacherRequest r = new RegisterTeacherRequest();
                r.setFirstName(row.get("firstName"));
                r.setLastName(row.get("lastName"));
                r.setEmail(row.get("email"));
                r.setDepartmentId(department(required(row, "department")).getId());
                String spec = row.get("specialization");
                r.setSpecializationId(spec == null ? null : specialization(spec).getId());
                r.setAcademicTitle(row.get("academicTitle"));
                r.setOfficeNumber(row.get("officeNumber"));
                return teachers.createTeacher(r).getUser();
            }
            case COURSES -> {
                CourseRequest r = new CourseRequest();
                r.setCourseCode(row.get("courseCode"));
                r.setCourseName(row.get("courseName"));
                r.setDepartmentId(department(required(row, "department")).getId());
                r.setCredits(whole(required(row, "credits"), "credits"));
                r.setDescription(row.get("description"));
                academic.createCourse(r);
                return null;
            }
            case SECTIONS -> {
                Course course = course(required(row, "courseCode"));
                Semester semester = semester(required(row, "semester"));
                String code = required(row, "sectionCode");
                Long existing = em.createQuery("select count(cs) from CourseSection cs where cs.course = :c"
                                + " and cs.semester = :s and upper(cs.sectionCode) = upper(:code)", Long.class)
                        .setParameter("c", course).setParameter("s", semester).setParameter("code", code)
                        .getSingleResult();
                if (existing > 0) {
                    throw new IllegalStateException("Section " + code + " of " + course.getCourseCode()
                            + " already exists in " + semester.getName() + ".");
                }
                CourseSectionRequest r = new CourseSectionRequest();
                r.setCourseId(course.getId());
                r.setSemesterId(semester.getId());
                r.setSectionCode(code);
                String capacity = row.get("capacity");
                r.setCapacity(capacity == null ? null : whole(capacity, "capacity"));
                academic.createCourseSection(r);
                return null;
            }
        }
        throw new IllegalStateException("Unknown kind " + kind);
    }

    // ---------- looking up by code or name ----------

    private Specialization specialization(String nameOrCode) {
        return one(em.createQuery("select s from Specialization s where lower(s.name) = lower(:v) or lower(s.code) = lower(:v)",
                Specialization.class).setParameter("v", nameOrCode).getResultList(), "specialization", nameOrCode);
    }

    private Department department(String codeOrName) {
        return one(em.createQuery("select d from Department d where lower(d.code) = lower(:v) or lower(d.name) = lower(:v)",
                Department.class).setParameter("v", codeOrName).getResultList(), "department", codeOrName);
    }

    private Course course(String code) {
        return one(em.createQuery("select c from Course c where lower(c.courseCode) = lower(:v)", Course.class)
                .setParameter("v", code).getResultList(), "course", code);
    }

    private Semester semester(String name) {
        return one(em.createQuery("select s from Semester s where lower(s.name) = lower(:v)", Semester.class)
                .setParameter("v", name).getResultList(), "semester", name);
    }

    private static <T> T one(List<T> found, String what, String value) {
        if (found.isEmpty()) {
            throw new IllegalArgumentException("Unknown " + what + " \"" + value + "\".");
        }
        if (found.size() > 1) {
            throw new IllegalArgumentException("More than one " + what + " is called \"" + value + "\".");
        }
        return found.get(0);
    }

    private static String required(CsvTable.Row row, String column) {
        String v = row.get(column);
        if (v == null) {
            throw new IllegalArgumentException(column + " is required.");
        }
        return v;
    }

    private static Integer whole(String value, String column) {
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(column + " must be a whole number, not \"" + value + "\".");
        }
    }

    private static String lower(String v) {
        return v == null ? null : v.toLowerCase(Locale.ROOT);
    }

    private static String messageOf(RuntimeException e) {
        if (e instanceof DataAccessException || e instanceof PersistenceException) {
            return "The database refused this row (a duplicate or a value that does not fit).";
        }
        String m = e.getMessage() == null ? "This row cannot be imported." : e.getMessage().trim();
        return m.endsWith(".") ? m : m + ".";
    }
}
