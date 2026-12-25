package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.StudyPlanViews.AddItem;
import com.educationalproject.studentlms.dto.StudyPlanViews.Program;
import com.educationalproject.studentlms.dto.StudyPlanViews.StudyPlan;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.ElectiveList;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.StudyPlanItem;
import com.educationalproject.studentlms.entity.StudyPlanItem.Season;
import com.educationalproject.studentlms.repository.CourseRepository;
import com.educationalproject.studentlms.repository.ElectiveListRepository;
import com.educationalproject.studentlms.repository.SpecializationRepository;
import com.educationalproject.studentlms.repository.StudyPlanItemRepository;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.RequestParsing;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Admins and registrars build each program's study plan. Every change is in the audit log. */
@Service
@Transactional
public class StudyPlanAdminService {

    private final StudyPlanItemRepository items;
    private final ElectiveListRepository lists;
    private final SpecializationRepository programs;
    private final CourseRepository courses;
    private final StudyPlanService plans;
    private final AuditService audit;

    public StudyPlanAdminService(StudyPlanItemRepository items, ElectiveListRepository lists,
                                 SpecializationRepository programs, CourseRepository courses, StudyPlanService plans,
                                 AuditService audit) {
        this.items = items;
        this.lists = lists;
        this.programs = programs;
        this.courses = courses;
        this.plans = plans;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<Program> programs() {
        Map<Integer, Integer> credits = items.findAll().stream().collect(Collectors.groupingBy(
                i -> i.getSpecialization().getId(), Collectors.summingInt(StudyPlanItem::planCredits)));
        return programs.findAll(Sort.by("name")).stream()
                .map(p -> new Program(p.getId(), p.getCode(), p.getName(), credits.getOrDefault(p.getId(), 0)))
                .toList();
    }

    @Transactional(readOnly = true)
    public StudyPlan plan(Integer programId) {
        return plans.ofProgram(program(programId));
    }

    public void addItem(Integer programId, AddItem request) {
        Specialization program = program(programId);
        InputValidation.requireValue(request.year(), "year");
        StudyPlanItem item = new StudyPlanItem();
        item.setSpecialization(program);
        item.setStudyYear(InputValidation.optionalRange(request.year(), "year", 1, 8));
        item.setSeason(RequestParsing.parseEnum(Season.class, request.season(), "season"));
        if ((request.courseId() == null) == (request.listId() == null)) {
            throw new IllegalArgumentException("Choose a course or an elective list");
        }
        if (request.courseId() != null) {
            Course course = course(request.courseId());
            if (items.existsBySpecializationIdAndCourseId(programId, course.getId())) {
                throw new IllegalStateException(course.getCourseCode() + " is already in this study plan");
            }
            item.setCourse(course);
        } else {
            ElectiveList list = list(request.listId());
            if (!list.getSpecialization().getId().equals(programId)) {
                throw new IllegalArgumentException("Elective list not found: " + request.listId());
            }
            InputValidation.requireValue(request.credits(), "credits");
            item.setElectiveList(list);
            item.setCredits(InputValidation.optionalRange(request.credits(), "credits", 1, 30));
        }
        items.save(item);
        record(program, null, describe(item));
    }

    public void removeItem(Integer itemId) {
        StudyPlanItem item = items.findById(itemId)
                .orElseThrow(() -> new IllegalArgumentException("Study plan line not found: " + itemId));
        record(item.getSpecialization(), describe(item), null);
        items.delete(item);
    }

    public Integer addList(Integer programId, String listName) {
        Specialization program = program(programId);
        String name = InputValidation.requireText(listName, "name", 100);
        if (lists.existsBySpecializationIdAndNameIgnoreCase(programId, name)) {
            throw new IllegalStateException("An elective list named " + name + " already exists");
        }
        ElectiveList list = new ElectiveList();
        list.setSpecialization(program);
        list.setName(name);
        list = lists.save(list);
        record(program, null, AuditService.values("electiveList", name));
        return list.getId();
    }

    public void removeList(Integer listId) {
        ElectiveList list = list(listId);
        if (items.existsByElectiveListId(listId)) {
            throw new IllegalStateException("The study plan uses the list " + list.getName() + "; take it out of the plan first");
        }
        record(list.getSpecialization(), AuditService.values("electiveList", list.getName()), null);
        lists.delete(list);
    }

    public void addToList(Integer listId, Integer courseId) {
        ElectiveList list = list(listId);
        Course course = course(InputValidation.requireValue(courseId, "courseId"));
        if (list.getCourses().stream().anyMatch(c -> c.getId().equals(course.getId()))) {
            throw new IllegalStateException(course.getCourseCode() + " is already on the list " + list.getName());
        }
        list.getCourses().add(course);
        record(list.getSpecialization(), null,
                AuditService.values("electiveList", list.getName(), "courseCode", course.getCourseCode()));
    }

    public void removeFromList(Integer listId, Integer courseId) {
        ElectiveList list = list(listId);
        Course course = course(courseId);
        if (list.getCourses().removeIf(c -> c.getId().equals(courseId))) {
            record(list.getSpecialization(),
                    AuditService.values("electiveList", list.getName(), "courseCode", course.getCourseCode()), null);
        }
    }

    // ---------- helpers ----------

    private void record(Specialization program, Map<String, Object> before, Map<String, Object> after) {
        var event = AuditService.event("STUDY_PLAN_CHANGED", "study plan", program.getId());
        if (before != null) {
            before.put("program", program.getName());
            event.before(before);
        }
        if (after != null) {
            after.put("program", program.getName());
            event.after(after);
        }
        audit.record(event);
    }

    private static Map<String, Object> describe(StudyPlanItem i) {
        return i.getCourse() != null
                ? AuditService.values("year", i.getStudyYear(), "season", i.getSeason().name(), "courseCode", i.getCourse().getCourseCode())
                : AuditService.values("year", i.getStudyYear(), "season", i.getSeason().name(),
                        "electiveList", i.getElectiveList().getName(), "credits", i.getCredits());
    }

    private Specialization program(Integer id) {
        return programs.findById(id).orElseThrow(() -> new IllegalArgumentException("Specialization not found: " + id));
    }

    private ElectiveList list(Integer id) {
        return lists.findById(id).orElseThrow(() -> new IllegalArgumentException("Elective list not found: " + id));
    }

    private Course course(Integer id) {
        return courses.findById(id).orElseThrow(() -> new IllegalArgumentException("Course not found: " + id));
    }
}
