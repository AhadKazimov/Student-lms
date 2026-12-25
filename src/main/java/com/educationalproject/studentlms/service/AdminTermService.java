package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AcademicYearRequest;
import com.educationalproject.studentlms.dto.SemesterRequest;
import com.educationalproject.studentlms.entity.AcademicYear;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.repository.AcademicYearRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.SemesterRepository;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.RequestParsing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Objects;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

/**
 * Academic years and their semesters. Rules:
 * <ul>
 *   <li>Every year and semester has a start and an end date, and ends after it starts.</li>
 *   <li>Year names are unique; semester names are unique within their year.</li>
 *   <li>A semester lies inside its year and does not overlap another semester of that year.</li>
 *   <li>A year's dates can only change if its semesters still fit inside.</li>
 *   <li>A semester can only be deleted while nothing points at it (sections, transcript rows).
 *       Years are never deleted: the database would delete their semesters with them.</li>
 * </ul>
 */
@Service
@Transactional
public class AdminTermService {

    private final AcademicYearRepository academicYearRepository;
    private final SemesterRepository semesterRepository;
    private final CourseSectionRepository courseSectionRepository;

    private final AuditService audit;

    public AdminTermService(AcademicYearRepository academicYearRepository,
                            SemesterRepository semesterRepository,
                            CourseSectionRepository courseSectionRepository,
                            AuditService audit) {
        this.audit = audit;
        this.academicYearRepository = academicYearRepository;
        this.semesterRepository = semesterRepository;
        this.courseSectionRepository = courseSectionRepository;
    }

    // ---------- academic years ----------

    public AcademicYear createAcademicYear(AcademicYearRequest request) {
        AcademicYear year = new AcademicYear();
        applyYear(year, request);
        return academicYearRepository.save(year);
    }

    public AcademicYear updateAcademicYear(Integer id, AcademicYearRequest request) {
        AcademicYear year = academicYearRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Academic year not found: " + id));
        com.educationalproject.studentlms.util.Versions.check(year.getVersion(), request.getVersion());
        applyYear(year, request);
        return academicYearRepository.save(year);
    }

    private void applyYear(AcademicYear year, AcademicYearRequest request) {
        String name = InputValidation.requireText(request.getName(), "name", 20);
        LocalDate start = RequestParsing.parseDate(request.getStartDate(), "startDate");
        LocalDate end = RequestParsing.parseDate(request.getEndDate(), "endDate");
        requireEndAfterStart(start, end);

        academicYearRepository.findByNameIgnoreCase(name)
                .filter(other -> !other.getId().equals(year.getId()))
                .ifPresent(other -> {
                    throw new IllegalStateException("An academic year named " + other.getName() + " already exists");
                });
        if (year.getId() != null) {
            for (Semester s : semesterRepository.findByAcademicYearId(year.getId())) {
                if (s.getStartDate() != null && s.getStartDate().isBefore(start)
                        || s.getEndDate() != null && s.getEndDate().isAfter(end)) {
                    throw new IllegalStateException("Semester " + s.getName() + " (" + s.getStartDate() + " to "
                            + s.getEndDate() + ") would no longer fit inside the year");
                }
            }
        }
        year.setName(name);
        year.setStartDate(start);
        year.setEndDate(end);
    }

    // ---------- semesters ----------

    public Semester createSemester(SemesterRequest request) {
        Semester semester = new Semester();
        applySemester(semester, request);
        return semesterRepository.save(semester);
    }

    public Semester updateSemester(Integer id, SemesterRequest request) {
        Semester semester = findSemester(id);
        com.educationalproject.studentlms.util.Versions.check(semester.getVersion(), request.getVersion());
        applySemester(semester, request);
        return semesterRepository.save(semester);
    }

    public void deleteSemester(Integer id) {
        Semester semester = findSemester(id);
        if (courseSectionRepository.existsBySemesterId(id)) {
            throw new IllegalStateException("Semester " + semester.getName()
                    + " has course sections; delete or move them first");
        }
        if (semesterRepository.countTranscriptRows(id) > 0) {
            throw new IllegalStateException("Semester " + semester.getName() + " appears on student transcripts");
        }
        audit.record(event("SEMESTER_DELETED", "semester", semester.getId())
                .before(values("name", semester.getName(), "startDate", String.valueOf(semester.getStartDate()),
                        "endDate", String.valueOf(semester.getEndDate()))));
        semesterRepository.delete(semester);
    }

    private Semester findSemester(Integer id) {
        return semesterRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Semester not found: " + id));
    }

    private void applySemester(Semester semester, SemesterRequest request) {
        Integer yearId = InputValidation.requireValue(request.getAcademicYearId(), "academicYearId");
        AcademicYear year = academicYearRepository.findById(yearId)
                .orElseThrow(() -> new IllegalArgumentException("Academic year not found: " + yearId));
        String name = InputValidation.requireText(request.getName(), "name", 30);
        LocalDate start = RequestParsing.parseDate(request.getStartDate(), "startDate");
        LocalDate end = RequestParsing.parseDate(request.getEndDate(), "endDate");
        requireEndAfterStart(start, end);
        String dropText = request.getDropDeadline();
        LocalDate dropDeadline = dropText == null || dropText.isBlank() ? null
                : RequestParsing.parseDate(dropText, "dropDeadline");
        if (dropDeadline != null && (dropDeadline.isBefore(start) || dropDeadline.isAfter(end))) {
            throw new IllegalArgumentException("dropDeadline must be between startDate and endDate");
        }

        if (year.getStartDate() != null && start.isBefore(year.getStartDate())
                || year.getEndDate() != null && end.isAfter(year.getEndDate())) {
            throw new IllegalArgumentException("The semester must lie inside " + year.getName() + " ("
                    + year.getStartDate() + " to " + year.getEndDate() + ")");
        }
        for (Semester other : semesterRepository.findByAcademicYearId(yearId)) {
            if (Objects.equals(other.getId(), semester.getId())) {
                continue;
            }
            if (other.getName().equalsIgnoreCase(name)) {
                throw new IllegalStateException(year.getName() + " already has a semester named " + other.getName());
            }
            if (other.getStartDate() != null && other.getEndDate() != null
                    && !start.isAfter(other.getEndDate()) && !end.isBefore(other.getStartDate())) {
                throw new IllegalStateException("The dates overlap " + other.getName() + " ("
                        + other.getStartDate() + " to " + other.getEndDate() + ")");
            }
        }
        semester.setAcademicYear(year);
        semester.setName(name);
        semester.setStartDate(start);
        semester.setEndDate(end);
        semester.setDropDeadline(dropDeadline);
        semester.setCreditLimit(InputValidation.optionalRange(request.getCreditLimit(), "creditLimit", 1, 100));
    }

    private static void requireEndAfterStart(LocalDate start, LocalDate end) {
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("endDate must be after startDate");
        }
    }
}
