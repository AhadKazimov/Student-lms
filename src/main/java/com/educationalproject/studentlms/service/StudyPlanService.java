package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.StudyPlanViews.CourseList;
import com.educationalproject.studentlms.dto.StudyPlanViews.PlanCourse;
import com.educationalproject.studentlms.dto.StudyPlanViews.PlanItem;
import com.educationalproject.studentlms.dto.StudyPlanViews.PlanTerm;
import com.educationalproject.studentlms.dto.StudyPlanViews.Progress;
import com.educationalproject.studentlms.dto.StudyPlanViews.StudyPlan;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.ElectiveList;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.StudyPlanItem;
import com.educationalproject.studentlms.entity.StudyPlanItem.Season;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.ElectiveListRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.SemesterRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.StudyPlanItemRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** How far a student is through their program's study plan, and which open courses it suggests to them. */
@Service
@Transactional(readOnly = true)
public class StudyPlanService {

    private static final Comparator<PlanCourse> BY_CODE = Comparator.comparing(PlanCourse::courseCode);

    private final StudyPlanItemRepository items;
    private final ElectiveListRepository lists;
    private final EnrollmentRepository enrollments;
    private final StudentRepository students;
    private final UserRepository users;
    private final SemesterRepository semesters;
    private final Clock clock;

    public StudyPlanService(StudyPlanItemRepository items, ElectiveListRepository lists, EnrollmentRepository enrollments,
                            StudentRepository students, UserRepository users, SemesterRepository semesters, Clock clock) {
        this.items = items;
        this.lists = lists;
        this.enrollments = enrollments;
        this.students = students;
        this.users = users;
        this.semesters = semesters;
        this.clock = clock;
    }

    /** Whether any program's plan or elective list has the course. */
    public boolean usesCourse(Integer courseId) {
        return items.existsByCourseId(courseId) || lists.existsByCoursesId(courseId);
    }

    public StudyPlan ofStudent(String email) {
        User user = users.findByEmail(email).orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        return planOf(students.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user")));
    }

    public StudyPlan ofStudent(Integer studentId) {
        return planOf(students.findById(studentId)
                .orElseThrow(() -> new IllegalArgumentException("Student not found: " + studentId)));
    }

    /** The plan alone, without a student's progress. */
    StudyPlan ofProgram(Specialization program) {
        return view(program, items.findBySpecialization(program.getId()), lists.findBySpecialization(program.getId()),
                null, Map.of(), null, null);
    }

    private StudyPlan planOf(Student student) {
        Specialization program = student.getSpecialization();
        List<StudyPlanItem> plan = items.findBySpecialization(program.getId());
        List<ElectiveList> choices = lists.findBySpecialization(program.getId());
        Map<Integer, Standing> standings = standings(enrollments.findByStudentId(student.getId()));
        LocalDate today = LocalDate.now(clock);
        Integer now = semesters.findAll().stream()
                .filter(s -> s.getStartDate() != null && s.getEndDate() != null
                        && !today.isBefore(s.getStartDate()) && !today.isAfter(s.getEndDate()))
                .map(s -> termIn(s, student.getAdmissionYear()))
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
        return view(program, plan, choices, standings, chosen(plan, choices, standings), now,
                com.educationalproject.studentlms.util.StudyYear.on(today, student.getAdmissionYear()));
    }

    // ---------- where the student stands ----------

    /** The student's best outcome in a course so far. */
    record Standing(Course course, Progress progress, String letter, Semester semester) {
    }

    /** By course id. Only submitted final grades count, as on the transcript; a course being taken again is TAKING. */
    static Map<Integer, Standing> standings(Collection<Enrollment> enrollments) {
        Map<Integer, Standing> best = new HashMap<>();
        for (Enrollment e : enrollments) {
            CourseSection section = e.getCourseSection();
            Progress progress;
            if ("DROPPED".equals(e.getStatus())) {
                continue;
            } else if (section.gradesLocked()) {
                if (e.getFinalGrade() == null || e.getLetterGrade() == null) {
                    continue;
                }
                progress = "F".equals(e.getLetterGrade()) ? Progress.FAILED : Progress.PASSED;
            } else if ("ACTIVE".equals(e.getStatus()) && !"CANCELLED".equals(section.getStatus())) {
                progress = Progress.TAKING;
            } else {
                continue;
            }
            Standing standing = new Standing(section.getCourse(), progress,
                    progress == Progress.TAKING ? null : e.getLetterGrade(), section.getSemester());
            best.merge(section.getCourse().getId(), standing, StudyPlanService::better);
        }
        return best;
    }

    /** Passed before taking before failed; of two passes, the better letter. */
    private static Standing better(Standing a, Standing b) {
        if (a.progress() != b.progress()) {
            return a.progress().ordinal() < b.progress().ordinal() ? a : b;
        }
        return a.letter() != null && b.letter() != null && b.letter().compareTo(a.letter()) < 0 ? b : a;
    }

    /**
     * Which of the student's courses fills which choice, by plan line. Each course fills one: passed ones first, then
     * those being taken, then failed ones. A course on several lists moves to another one when that makes room.
     * A course the plan has as a fixed one never fills a choice.
     */
    private static Map<Integer, Standing> chosen(List<StudyPlanItem> plan, List<ElectiveList> lists,
                                                 Map<Integer, Standing> standings) {
        Set<Integer> fixed = fixedCourses(plan);
        Map<Integer, Set<Integer>> options = lists.stream().collect(Collectors.toMap(ElectiveList::getId,
                l -> l.getCourses().stream().map(Course::getId).collect(Collectors.toSet())));
        List<StudyPlanItem> lines = plan.stream().filter(i -> i.getElectiveList() != null)
                .sorted(Comparator.comparing(StudyPlanItem::term).thenComparing(StudyPlanItem::getId)).toList();
        Map<Integer, Standing> chosen = new HashMap<>();
        standings.values().stream()
                .filter(s -> !fixed.contains(s.course().getId()))
                .sorted(Comparator.comparing(Standing::progress).thenComparing(s -> s.course().getCourseCode()))
                .forEach(s -> place(s, lines, options, chosen, new HashSet<>()));
        return chosen;
    }

    /** Puts the course on the first free line it fits, or on one whose course can move elsewhere. */
    private static boolean place(Standing s, List<StudyPlanItem> lines, Map<Integer, Set<Integer>> options,
                                 Map<Integer, Standing> chosen, Set<Integer> tried) {
        List<StudyPlanItem> fitting = lines.stream()
                .filter(i -> options.get(i.getElectiveList().getId()).contains(s.course().getId())).toList();
        for (StudyPlanItem i : fitting) {
            if (chosen.putIfAbsent(i.getId(), s) == null) {
                return true;
            }
        }
        for (StudyPlanItem i : fitting) {
            if (tried.add(i.getId()) && place(chosen.get(i.getId()), lines, options, chosen, tried)) {
                chosen.put(i.getId(), s);
                return true;
            }
        }
        return false;
    }

    private static Set<Integer> fixedCourses(List<StudyPlanItem> plan) {
        return plan.stream().filter(i -> i.getCourse() != null).map(i -> i.getCourse().getId()).collect(Collectors.toSet());
    }

    /**
     * The semester's place in the student's program (see StudyPlanItem.termOf), or null when it cannot be told: it is
     * the season it starts in, of the study year counted from the year of admission.
     */
    static Integer termIn(Semester semester, Integer admissionYear) {
        LocalDate start = semester.getStartDate();
        if (start == null || admissionYear == null) {
            return null;
        }
        int month = start.getMonthValue();
        Season season = month >= 8 ? Season.FALL : month >= 6 ? Season.SUMMER : Season.SPRING;
        int year = com.educationalproject.studentlms.util.StudyYear.academicYear(start) - admissionYear + 1;
        return StudyPlanItem.termOf(year, season);
    }

    // ---------- the view ----------

    /** standings null: a plan without a student. */
    private static StudyPlan view(Specialization program, List<StudyPlanItem> plan, List<ElectiveList> lists,
                                  Map<Integer, Standing> standings, Map<Integer, Standing> chosen, Integer now,
                                  Integer yearOfStudy) {
        Map<Integer, List<StudyPlanItem>> byTerm = plan.stream()
                .collect(Collectors.groupingBy(StudyPlanItem::term, TreeMap::new, Collectors.toList()));
        List<PlanTerm> terms = byTerm.entrySet().stream().map(t -> {
            List<PlanItem> views = t.getValue().stream().map(i -> item(i, standings, chosen.get(i.getId()))).toList();
            StudyPlanItem first = t.getValue().get(0);
            return new PlanTerm(first.getStudyYear(), first.getSeason(),
                    t.getValue().stream().mapToInt(StudyPlanItem::planCredits).sum(), t.getKey().equals(now), views);
        }).toList();

        Set<Integer> fixed = fixedCourses(plan);
        List<CourseList> choices = lists.stream()
                .map(l -> new CourseList(l.getId(), l.getName(), l.getCourses().stream()
                        .map(c -> course(c, standings)).sorted(BY_CODE).toList()))
                .toList();
        Set<Integer> used = new HashSet<>(fixed);
        chosen.values().forEach(s -> used.add(s.course().getId()));
        List<PlanCourse> others = standings == null ? List.of() : standings.values().stream()
                .filter(s -> !used.contains(s.course().getId()))
                .map(s -> course(s.course(), standings)).sorted(BY_CODE).toList();

        List<PlanItem> all = terms.stream().flatMap(t -> t.items().stream()).toList();
        return new StudyPlan(program.getId(), program.getCode(), program.getName(),
                plan.stream().mapToInt(StudyPlanItem::planCredits).sum(), credits(all, Progress.PASSED),
                credits(all, Progress.TAKING), terms, choices, others, yearOfStudy);
    }

    private static int credits(List<PlanItem> all, Progress progress) {
        return all.stream().filter(i -> i.status() == progress && i.course().credits() != null)
                .mapToInt(i -> i.course().credits()).sum();
    }

    private static PlanItem item(StudyPlanItem i, Map<Integer, Standing> standings, Standing choice) {
        if (i.getCourse() != null) {
            PlanCourse c = course(i.getCourse(), standings);
            return new PlanItem(i.getId(), null, null, i.planCredits(), c, c.status());
        }
        PlanCourse c = choice == null ? null : course(choice.course(), standings);
        return new PlanItem(i.getId(), i.getElectiveList().getId(), i.getElectiveList().getName(), i.planCredits(), c,
                c != null ? c.status() : standings == null ? null : Progress.TODO);
    }

    private static PlanCourse course(Course c, Map<Integer, Standing> standings) {
        Standing s = standings == null ? null : standings.get(c.getId());
        return new PlanCourse(c.getId(), c.getCourseCode(), c.getCourseName(), c.getCredits(),
                s != null ? s.progress() : standings == null ? null : Progress.TODO, s == null ? null : s.letter(),
                s == null || s.semester() == null ? null : s.semester().getName(),
                EnrollmentRules.prerequisiteCodes(c));
    }

    // ---------- choosing courses ----------

    /** Why an open section is worth the student's attention; the order in which they are listed. */
    public enum Suggestion { PLANNED, REPEAT, ELECTIVE, LATER, OTHER }

    /**
     * What the student's plan says about courses they could take: planned holds "courseId/semesterId" for fixed
     * courses due by that semester, the others hold course ids. listNames: the elective lists a course is on.
     */
    record Suggestions(Set<String> planned, Set<Integer> repeat, Map<Integer, String> electives, Set<Integer> later,
                       Map<Integer, Standing> standings) {

        Suggestion of(CourseSection section) {
            Integer course = section.getCourse().getId();
            return planned.contains(key(course, section.getSemester())) ? Suggestion.PLANNED
                    : repeat.contains(course) ? Suggestion.REPEAT
                    : electives.containsKey(course) ? Suggestion.ELECTIVE
                    : later.contains(course) ? Suggestion.LATER : Suggestion.OTHER;
        }

        static String key(Integer courseId, Semester semester) {
            return courseId + "/" + semester.getId();
        }

        /** For "in (...)", which needs at least one value: no course has id 0. */
        static Collection<Integer> orNone(Collection<Integer> ids) {
            return ids.isEmpty() ? List.of(0) : ids;
        }
    }

    Suggestions suggestions(Student student, List<Enrollment> taken, List<Semester> open) {
        List<StudyPlanItem> plan = items.findBySpecialization(student.getSpecialization().getId());
        List<ElectiveList> choices = lists.findBySpecialization(student.getSpecialization().getId());
        Map<Integer, Standing> standings = standings(taken);
        Set<Integer> fixed = fixedCourses(plan);

        Set<Integer> repeat = standings.values().stream().filter(s -> s.progress() == Progress.FAILED)
                .map(s -> s.course().getId()).collect(Collectors.toSet());
        Set<String> planned = new HashSet<>();
        Set<Integer> later = new HashSet<>();
        for (StudyPlanItem i : plan) {
            if (i.getCourse() == null || standings.containsKey(i.getCourse().getId())) {
                continue;
            }
            later.add(i.getCourse().getId());
            for (Semester s : open) {
                Integer term = termIn(s, student.getAdmissionYear());
                if (term == null || i.term() <= term) {
                    planned.add(Suggestions.key(i.getCourse().getId(), s));
                }
            }
        }

        // A list is still open while one of its choices is neither passed nor being taken.
        Map<Integer, Standing> chosen = chosen(plan, choices, standings);
        Set<Integer> openLists = plan.stream().filter(i -> i.getElectiveList() != null)
                .filter(i -> chosen.get(i.getId()) == null || chosen.get(i.getId()).progress() == Progress.FAILED)
                .map(i -> i.getElectiveList().getId()).collect(Collectors.toSet());
        Map<Integer, String> electives = new LinkedHashMap<>();
        choices.stream().filter(l -> openLists.contains(l.getId())).forEach(l -> l.getCourses().stream()
                .map(Course::getId).filter(c -> !fixed.contains(c) && !standings.containsKey(c))
                .forEach(c -> electives.merge(c, l.getName(), (a, b) -> a + ", " + b)));
        return new Suggestions(planned, repeat, electives, later, standings);
    }
}
