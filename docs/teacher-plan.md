# Teacher screens plan

**Decided:** weights in a section may not add up to more than 100%; teachers can edit and delete their own assessments and materials, with safe rules. Built like the student side: the same layout, API client, tests and packaging.

## Why the backend needs work first

The teacher API almost only *writes*: a teacher can create assessments and materials, grade, mark attendance and send exam papers, but apart from their own exam papers they cannot list anything. A screen can't show "my sections", the students in them, or the work waiting to be graded. Two rules also get in the way of a real screen:

- **Attendance can't be corrected.** Marking the same student for the same class twice hits the database's unique key and fails with 409, so a wrong mark is permanent. Dropped students can also be marked.
- **Weights can add up to more than 100%**, which makes course grades meaningless.

## Phase T0: backend ✅ done

Every endpoint checks that the teacher teaches the section (403 otherwise), like the existing ones.

| Endpoint | For |
|---|---|
| `GET /api/teacher/sections` | My sections: course, semester, status, my role, active students, class times |
| `GET /api/teacher/sections/{id}/students` | The class list: student, email, university number, final grade |
| `GET /api/teacher/sections/{id}/assessments` | Assessments with counts: submitted, graded, students; and the weight still free |
| `GET /api/teacher/assessments/{id}/submissions` | Every active student with their submission (text, link, time, late, score, feedback) or none |
| `GET /api/teacher/sections/{id}/materials` | Posted materials |
| `GET /api/teacher/attendance?scheduleId=&date=` | The register for one class meeting: each active student and their mark, if any |
| `GET /api/teacher/feedback` | My ratings: average, count, and comments (anonymous, as today) |
| `POST /api/teacher/sections/{id}/calculate-grades` | Work out and save final grades for the whole class at once (today it's one student per call) |
| `PUT` / `DELETE /api/teacher/assessments/{id}` | Edit; delete only while nobody has submitted |
| `PUT` / `DELETE /api/teacher/materials/{id}` | Edit and delete |

**Rule changes**
- **Attendance:** marking a student again for the same class and date *changes* the mark instead of failing. Only ACTIVE enrollments can be marked.
- **Weights:** creating or editing an assessment that would take the section past 100% gets 409, naming the weight still free.
- **Editing an assessment:** max points can't drop below a score already given.

## Phase T1: shared frontend changes ✅ done
- The menu depends on the role: student or teacher. Only admins still see the "not built yet" note.
- Messages and Account are shared by both roles as they are.

## Phase T2: teacher screens ✅ done

| Screen | What it does |
|---|---|
| Dashboard | Today's classes with a "Take attendance" button; work waiting to be graded, per assessment |
| My sections | Cards per semester: course, students, class times |
| Section page, tab **Students** | Class list with final grades; "Calculate final grades" |
| Section page, tab **Assessments** | List with submitted/graded counts and weight left; create, edit, delete |
| Grading | One assessment: every student, ungraded first; score (checked against max points) and feedback inline, save one at a time |
| Section page, tab **Materials** | Post a link, edit, delete |
| Section page, tab **Attendance** | Pick a class meeting (only past dates on that weekday in the semester); the register with Present / Late / Excused / Absent per student and a note; "Mark unmarked as present" to start from; only changed rows are saved |
| Exam papers | Send a paper (type and link) for admin review; see status and the admin's comment |
| My ratings | Average, count and comments |

## Phase T3: checks
- ✅ Frontend tests for every screen with the fake backend (`src/pages/teacher/TeacherScreens.test.tsx`, 16 tests, today fixed to 16 September 2026); backend unit and real-database tests for every new endpoint and rule (T0).
- Try it as Nigar on the running app. Grading and attendance change data, so that check uses test records created for it and removed afterwards, or is shown to you first.
- README and this plan updated.

## Later
Admin screens: courses, sections, rooms, timetable, users, exam paper review. The admin API already lists and edits everything, so that is mostly frontend work.
