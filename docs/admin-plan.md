# Admin screens plan

The last part of the frontend. Students and teachers have their screens. Admins still see a "not built yet" note.

## Decisions
- **Semesters:** admins can create and edit semesters, plus the academic years they belong to. Departments and specializations stay read-only, because they rarely change.
- **New accounts:** the admin types a starting password of 8 to 72 characters and gives it to the person, who can change it under Account. No database change is needed.

## What the API has already
- **Courses, sections, buildings, rooms, class times:** list, create, edit and safe delete. Delete is refused while anything depends on the item.
- **Teacher assignment:** assign and unassign teachers. Assigning is refused if it would give the teacher two classes at the same time.
- **Clash checks:** a new class time is checked for room and teacher clashes.
- **Enrollments:** a section's enrollments, with drop and reinstate.
- **Lists:**
  - students and teachers, with student detail and transcript
  - a teacher's ratings
  - departments, specializations, semesters
- **Exam papers:** list by status, and review (approve, or reject with a comment).
- **Accounts:** create students and teachers. Activate and deactivate a user, refused for your own account. Reset a password.

## Phase A0: backend gaps ✅ done
1. **User list:** `GET /api/admin/users?role=&q=`. The student and teacher lists have no user id and no active flag, so the Users screen could not deactivate someone or reset their password. Each row gets: user id, name, email, role, active, and the student or teacher id. Search matches name, email or university number.
2. **Academic years:** `GET`, `POST` and `PUT /api/admin/academic-years`. Rules: a name like "2026-2027" that is unique, and an end date after the start date.
3. **Semesters:** `POST`, `PUT` and `DELETE /api/admin/semesters`.
   - The name must be unique within its year.
   - The dates must fall inside the academic year.
   - Semesters of the same year cannot overlap.
   - Delete is refused while the semester has sections.
4. **Tests:** unit and real-database tests for each rule, plus the README rows.

## Phase A1: shared frontend changes ✅ done
- The admin menu: Dashboard, Users, Courses, Sections, Timetable, Rooms, Semesters, Exam papers, Messages.
- The "not built yet" note goes away.

## Phase A2: admin screens ✅ done

| Screen | What it does |
|---|---|
| Dashboard | Exam papers waiting for review; sections with no teacher; sections that are full or nearly full; counts of students, teachers and sections this semester |
| Users | One list with a role filter and search. Shows who is deactivated. Create a student (specialization, admission year, university number) or a teacher (department, title, office). Activate or deactivate, and reset a password, after an "Are you sure?" |
| Student page | Details, enrollments and transcript |
| Teacher page | Details, sections taught and ratings |
| Courses | List by department; create, edit, delete |
| Sections | Filter by semester and course. Shows the number enrolled out of capacity, teachers and status. Create, edit, delete |
| Section page | Teachers (assign, unassign), class times, and enrollments (drop, reinstate) |
| Timetable | A week grid for a semester, which can be filtered by room or teacher. Add, edit and delete class times; clash refusals are shown as the API words them |
| Rooms | Buildings and their rooms; create, edit, delete |
| Semesters | Academic years and their semesters; create and edit; delete when empty |
| Exam papers | Pending first; open the paper; approve, or reject with a comment |

The rules for every screen:
- Each delete, drop, deactivate and password reset asks first.
- The backend has the last word. The screens check the same things early to explain them.
- A new password is typed once by the admin and never shown again.

## Phase A3: checks
- ✅ Frontend tests for every screen against the fake backend (`src/pages/admin/AdminScreens.test.tsx`). The section and timetable lists now give each teacher's id with the name, so a teacher can be unassigned.
- Backend tests for every A0 endpoint and rule.
- A look at every screen on the running app as admin, reading only. Anything that writes uses test records that are removed afterwards, or is shown to you first.
- The README and this plan get updated.

## Later
- Editing a student's or teacher's profile details. There is no endpoint for this yet.
- Creating departments and specializations.
- Requiring a new password at the first login.
