package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AdminViews.GraduateView;
import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.dto.StudyPlanViews.Progress;
import com.educationalproject.studentlms.entity.ElectiveList;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.StudyPlanItem;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.ElectiveListRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.StudyPlanItemRepository;
import com.educationalproject.studentlms.service.StudyPlanService.Standing;
import com.educationalproject.studentlms.util.Paging;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Active students who have passed everything in their program's study plan, for staff to mark as graduated. */
@Service
@Transactional(readOnly = true)
public class GraduationService {

    private record Finished(Student student, int credits) {
    }

    private record Plan(List<StudyPlanItem> items, List<ElectiveList> lists) {
    }

    private final StudentRepository students;
    private final EnrollmentRepository enrollments;
    private final StudyPlanItemRepository items;
    private final ElectiveListRepository lists;

    public GraduationService(StudentRepository students, EnrollmentRepository enrollments,
                             StudyPlanItemRepository items, ElectiveListRepository lists) {
        this.students = students;
        this.enrollments = enrollments;
        this.items = items;
        this.lists = lists;
    }

    public PageView<GraduateView> ready(Integer page, Integer size) {
        PageRequest p = Paging.of(page, size);
        List<Finished> all = finished();
        return new PageView<>(all.stream().skip(p.getOffset()).limit(p.getPageSize()).map(this::view).toList(),
                p.getPageNumber(), p.getPageSize(), all.size());
    }

    public long countReady() {
        return finished().size();
    }

    private GraduateView view(Finished f) {
        Student s = f.student();
        User u = s.getUser();
        return new GraduateView(s.getId(), u.getFirstName() + " " + u.getLastName(), u.getEmail(),
                s.getSpecialization().getName(), s.getAdmissionYear(), f.credits(),
                enrollments.countUnfinishedByStudentId(s.getId()));
    }

    /** By name. The query leaves few to look at closely: whether their electives fill every choice takes matching. */
    private List<Finished> finished() {
        List<Student> likely = students.findLikelyGraduates();
        if (likely.isEmpty()) {
            return List.of();
        }
        Map<Integer, List<Enrollment>> graded = enrollments.findGradedByStudents(likely.stream().map(Student::getId).toList())
                .stream().collect(Collectors.groupingBy(e -> e.getStudent().getId()));
        Map<Integer, Plan> plans = new HashMap<>();
        List<Finished> finished = new ArrayList<>();
        for (Student s : likely) {
            Plan plan = plans.computeIfAbsent(s.getSpecialization().getId(),
                    id -> new Plan(items.findBySpecialization(id), lists.findBySpecialization(id)));
            Map<Integer, Standing> standings = StudyPlanService.standings(graded.getOrDefault(s.getId(), List.of()));
            Map<Integer, Standing> chosen = StudyPlanService.chosen(plan.items(), plan.lists(), standings);
            List<Standing> passed = plan.items().stream()
                    .map(i -> i.getCourse() != null ? standings.get(i.getCourse().getId()) : chosen.get(i.getId()))
                    .filter(x -> x != null && x.progress() == Progress.PASSED).toList();
            if (passed.size() == plan.items().size()) {
                finished.add(new Finished(s, passed.stream()
                        .mapToInt(x -> x.course().getCredits() == null ? 0 : x.course().getCredits()).sum()));
            }
        }
        return finished;
    }
}
