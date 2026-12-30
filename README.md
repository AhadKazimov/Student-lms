# Student LMS

[![Tests](https://github.com/AhadKazimov/Student-lms/actions/workflows/tests.yml/badge.svg)](https://github.com/AhadKazimov/Student-lms/actions/workflows/tests.yml)

A REST API for a university learning management system. Admins set up courses, sections, rooms and timetables; teachers post materials, create assessments, grade work and take attendance; students enroll, submit work, see grades and transcripts, and rate their teachers. Everyone can message each other.

It comes with a React web app (in `frontend/`) for students; teacher and admin screens are still to come. Spring Boot serves the app and the API together, from one jar on one port.

**Stack:** Java 25 · Spring Boot 4.1 · Spring Security with JWT · Spring Data JPA · MySQL 8 · springdoc (Swagger UI) · Maven (wrapper included)
**Frontend:** React 19 · TypeScript · Vite · React Router · TanStack Query · Vitest

---

## Run with Docker

The quickest way to try the LMS: Docker builds the app (API and web app) and runs it with its own MySQL. Nothing else needs to be installed, not even Java or Node.

1. Install [Docker Desktop](https://www.docker.com/products/docker-desktop/) (Windows, macOS) or Docker Engine with the Compose plugin (Linux).
2. Copy `.env.example` to `.env` and fill in the four values. It explains how to make the token key. `.env` is git-ignored.
3. Start it:
   ```powershell
   docker compose up -d --build
   ```
   The first build takes a few minutes; it downloads Maven, Node and the libraries.
4. Open **http://localhost:8080** and log in as `admin@university.edu` with the `ADMIN_PASSWORD` from `.env`. You must choose a new password first.
5. Emails: every email the LMS sends lands in a test inbox, **http://localhost:8025** (Mailpit), in the language of the person it is for. None is delivered to a real address. To send real email, set `MAIL_HOST` and the other mail lines in `.env`.

The database starts empty and the app builds its tables on the first start (see "2. Create the database" below). Without sample data there is only the admin account: add people, courses and sections on the screens, or with **Import** (CSV).

### Sample data

To try the LMS with realistic data, set `SAMPLE_PASSWORD` in `.env` (at least 8 characters) **before the first start**. The app then loads, once:

- 6 teachers and 62 students, all logging in with `SAMPLE_PASSWORD`;
- 9 courses in 11 sections of the current semester (besides those of the study plan below), with class times, assessments, handed-in work (some graded, some waiting) and four weeks of attendance. The dates follow the day it is loaded: the semester is about three and a half months under way, the last homework was due a few days ago and the final exam is due in about four weeks;
- the next semester, with CS201, MATH201 and PHYS102 open for enrollment, so students can enroll and drop a course again;
- a sample admin and a sample registrar, for trying those screens without the real admin account;
- a Computer Science program with a four-year study plan (128 credits, after the one Khazar University publishes) and a second-year student in it, with one failed course to take again and 10 courses open next semester;
- sections to try the limits on: CS102-A has one place left, CS201-A is full, PHYS102-L is nearly full, BUS101-B is closed, and all work in BUS210-A is graded, ready to submit final grades.

| Who | Login |
|---|---|
| Teacher with two sections (CS101-A, CS102-A) | `nigar.huseynova@university.edu` |
| Teacher with 35 students in MATH101-A and work to grade | `leyla.mammadova@sample.university.edu` |
| Student in three courses | `ali.valiyev@university.edu` |
| Student with graded and waiting work | `aysel.mammadli@sample.university.edu` |
| Student with a study plan | `nihad.quliyev@sample.university.edu` |
| Admin | `rauf.ismayilov@sample.university.edu` |
| Registrar | `sevda.karimli@sample.university.edu` |

The other sample accounts are under **Users** as admin; their emails end in `@sample.university.edu`. To start again without it, or with a different password, run `docker compose down -v` (this deletes all data) and start again. The sample data is in `src/main/resources/sample-data`; outside Docker it is loaded the same way when `app.sample-data.password` is set. Sample data loaded before the next semester and the admin and registrar were added gets them at the next start with the password set; nothing else changes. Never set it on a real university's database: the sample admin would log in with the sample password.

| What | Command |
|---|---|
| Follow the app's log | `docker compose logs -f app` |
| Stop (the data is kept) | `docker compose down` |
| Start again after changing the code | `docker compose up -d --build` |
| Open the database | `docker compose exec db mysql -u lms -p lms_db` (password: `DB_PASSWORD`) |
| Delete everything, including all data | `docker compose down -v` |

- The data lives in the Docker volume `db-data`. MySQL is not reachable from outside Docker; only the app's port is published (`LMS_PORT`, 8080 by default).
- The app runs as an ordinary user, and the image holds no secrets: they come from `.env` when the containers start.
- Times use `LMS_TIMEZONE` (default `Asia/Baku`).
- Email and Microsoft sign-in stay off. To turn them on, add their settings to the `app` service's `environment` in `docker-compose.yml` as environment variables, for example `APP_MAIL_ENABLED: "true"` and `SPRING_MAIL_HOST` (see "Email notifications" and "Sign in with Microsoft").
- Every push to GitHub also builds the image, starts it with MySQL and checks it (the Docker job in `.github/workflows/tests.yml`).

## Setup

To develop without Docker:


### 1. Requirements
- JDK 25
- MySQL 8 running on `localhost:3306`
- Node.js 24 or newer, only to work on the frontend (`winget install OpenJS.NodeJS.LTS`); packaging downloads its own

### 2. Create the database

```sql
CREATE DATABASE lms_db;
```

That is all: on its first start the app creates the tables with [Flyway](https://documentation.red-gate.com/flyway), from the numbered files in `src/main/resources/db/migration`. On every later start it applies any new ones.

- A database created before Flyway (with the tables already loaded from `db/schema.sql`) is marked as version 1 on its first start and left as it is.
- Hibernate still never changes tables (`spring.jpa.hibernate.ddl-auto=validate`): the app checks at startup that the tables match the code and stops if they do not.
- `db/schema.sql` is a readable picture of the whole schema. `SchemaSnapshotTest` fails if it and the real database differ.

### Backups

```powershell
powershell -File scripts\backup.ps1
```

Writes `backups/lms_db_<date>_<time>.sql` (git-ignored) with a consistent copy taken while the app runs, and keeps the newest 14 (`-Keep 30`, `-Dir D:\lms-backups` to change). It uses the same settings files as the app and never puts the password on a command line.

```powershell
powershell -File scripts\restore-check.ps1
```

Loads the newest backup into a scratch database (`lms_restore_check`), compares the row count of every table with `lms_db`, and drops the scratch database. It only reads `lms_db`. Run it now and then: a backup that has never been restored is not a backup.

Two things the scripts do not do for you:
- **Run on a schedule.** For example, a daily Windows Task Scheduler task with the program `powershell.exe` and the arguments `-NoProfile -ExecutionPolicy Bypass -File C:\path\to\student-lms\scripts\backup.ps1`.
- **Keep a copy somewhere else.** A backup on the same disk as the database is lost together with it, so copy the `backups` folder to another drive or a cloud folder.

### 3. Add your secrets

Secrets are kept out of git in `src/main/resources/application-local.properties`. Copy the example and fill it in:

```powershell
Copy-Item src/main/resources/application-local.properties.example src/main/resources/application-local.properties
```

| Key | What to put |
|---|---|
| `spring.datasource.password` | Your MySQL `root` password |
| `app.jwt.secret` | A long random string, **at least 32 characters**, used to sign login tokens |
| `app.admin.password` | Password for the admin account created on first start |

The database URL and user are in `application.properties` (`jdbc:mysql://localhost:3306/lms_db`, user `root`).

### 4. Run

```powershell
.\mvnw.cmd spring-boot:run
```

The API listens on `http://localhost:8080`. On first start an admin account is created: **`admin@university.edu`** with the password from `app.admin.password`. The first login asks for a new password before anything else works; while the admin still has the password from that setting, every start of the app asks for it again.

### 5. Run as one app (API + web app)

```powershell
.\mvnw.cmd package
cd src\main\resources
java -jar ..\..\..\target\student-lms-0.0.1-SNAPSHOT.jar
```

Open **http://localhost:8080**. `package` runs the tests, downloads its own Node.js into `target/` (nothing is installed on your computer), builds the web app and puts it into the jar. Add `-DskipFrontend=true` to package only the API.

The jar never contains `application-local.properties`, so it holds no secrets. When started with `java -jar`, it reads that file from the folder it is started in (that is why the example starts it from `src\main\resources`). On a server, put the file next to the jar or set `SPRING_DATASOURCE_PASSWORD`, `APP_JWT_SECRET` and `APP_ADMIN_PASSWORD` instead.

### 6. Work on the frontend

For instant reload while changing the web app, run the backend with `.\mvnw.cmd spring-boot:run`, then in a second terminal:

```powershell
cd frontend
npm install
npm run dev
```

Open **http://localhost:5173**. The dev server forwards `/api` calls to the backend on port 8080. Needs Node.js 24 or newer. Students get a dashboard, weekly timetable, their courses (assessments, submitting work, materials, grade breakdown, rating teachers), enrolling with seat counts and time-clash warnings, attendance, transcript, messages and a change-password page. Teacher and admin screens are not built yet; they see a note saying so.

---

## Using the API

### In the browser: Swagger UI

With the app running, open **http://localhost:8080/swagger-ui.html**. It lists every endpoint with its fields, and you can call them from the page:

1. Open `POST /api/auth/login`, click **Try it out**, enter an email and password, and **Execute**.
2. Copy the `token` from the response.
3. Click **Authorize** at the top, paste the token, and confirm. Every request from the page now sends it.

The page remembers the token in this browser until you log out from the Authorize dialog. The docs themselves need no login (they describe endpoints, not data); every API call still needs a token. To turn the docs off, set `springdoc.api-docs.enabled=false` and `springdoc.swagger-ui.enabled=false`.

### Logging in with curl or another client


```http
POST /api/auth/login
Content-Type: application/json

{ "email": "admin@university.edu", "password": "..." }
```

The response contains a `token`. Send it on every other request:

```http
Authorization: Bearer <token>
```

Tokens are valid for 10 hours (`app.jwt.expiration-ms`). A user's role is read from the database on every request, not from the token. Deactivated users (`is_active = false`) cannot log in, and their existing tokens stop working.

### Paged lists
Lists that grow with every student or term come a page at a time: `{ "items": [...], "page": 0, "size": 50, "total": 1240 }`.
- `page` counts from 0; `size` is 1 to 200 (50 when not given). Anything else gets 400.
- Each list has a fixed, complete order, so nothing appears twice or goes missing between pages.
- Search filters (`q`) apply before paging, so a search finds matches on every page.
- Paged: admin users, courses and sections, a section's enrollments, the open sections a student can join, and your conversations. Messages go back by id instead (see Messaging).
- Not paged, because they stay small or are drawn whole: departments, specializations, academic years, semesters, buildings, rooms, and the class times of a timetable.

### Errors

Every error has the same shape:

```json
{ "error": "capacity must be between 1 and 10000" }
```

| Status | Meaning |
|---|---|
| 400 | Bad input: a missing or invalid field, an unknown id, a body that is not valid JSON, or a field of the wrong type (`recipientId has a value of the wrong type`) |
| 401 | Not logged in, or the token is invalid or expired |
| 403 | Logged in, but not allowed (wrong role, not your course, account deactivated), or `Change your password first` |
| 404 | No such address (`Not found: /api/...`) |
| 405 | The address exists, but not for this method; the `Allow` header lists the ones that work |
| 409 | Conflicts with existing data: duplicate, section full, room already booked, ... — or someone else saved the record first (`"code": "STALE_VERSION"`, see below), or enrolled students would have two classes at once (`"code": "STUDENT_CLASHES"`, see [Timetable rules](#timetable)) |
| 415 | The body is not sent as JSON |
| 429 | Too many failed logins; the `Retry-After` header says how many seconds to wait |

The message is in the language of the request's `Accept-Language` header: English (`en`, also for any other language), Azerbaijani (`az`) or Russian (`ru`). The web app sends the language picked on screen. See **Languages**.

### Importing from CSV

The admin **Import** page adds many students, teachers, courses or sections at once:

1. Choose what to import and download the template. The columns are:
   - students: `firstName, lastName, email, universityNumber, specialization, admissionYear`
   - teachers: `firstName, lastName, email, department`, optional `specialization, academicTitle, officeNumber`
   - courses: `courseCode, courseName, department, credits`, optional `description`
   - sections: `courseCode, semester, sectionCode`, optional `capacity`

   Related records are named by their code or name (department code, specialization name, course code,
   semester name), never by id. Import courses before the sections that use them.
2. Upload the file. It is checked row by row with the same rules as adding one record by hand, and nothing is
   saved: the report lists each row with a problem (rows numbered as in the spreadsheet, the header is row 1),
   including repeats within the file such as the same email twice.
3. When every row is OK, import: all rows are saved in one transaction, so either all go in or none do.
4. New students and teachers start with one-time login codes. Download the list of names, emails and codes
   right away (it is shown only once), hand the codes out, then delete the file.

Files: UTF-8 (Excel: *Save as → CSV UTF-8*; its byte-order mark is fine), comma or semicolon separated, quoted
fields may hold commas and line breaks, up to 5 MB and 5,000 rows. Each import is logged once in the audit log
(`IMPORT`, with the kind, file name and row count), plus the usual entry for each account created.

### Editing at the same time

Every record people edit (departments, specializations, courses, sections, buildings, rooms, class times, academic years, semesters,
assessments, materials, announcements, and submitted work when grading) carries a `version` in what the API returns. Every edit
(the `PUT` endpoints and `POST /api/teacher/grade`) must send back the version it started from:

```json
{ "sectionCode": "A", "capacity": 40, "status": "ACTIVE", "version": 3 }
```

- No `version`: **400**.
- The record changed since that version: **409** with
  `{ "error": "Someone else changed this since you opened it. Reload to see their change.", "code": "STALE_VERSION" }`,
  and nothing is saved. Two saves at the very same moment get the same answer for the one that commits second.
- Grading answers with the work's new `version`, so the same screen can change the grade again.

On the screens a 409 shows that message with a **Reload** button: it takes the other person's version and keeps
what you typed, so saving again replaces their change knowingly (or Cancel keeps it).

Dates use `2026-12-31`, times `09:30`, date-times `2026-12-31T23:59`. Values such as `type`, `status` and `dayOfWeek` accept any letter case. Ids must be whole numbers.

---

## Endpoints

### Public

| Method | Path | Body |
|---|---|---|
| POST | `/api/auth/login` | `email`, `password` (or a one-time code) |
| GET | `/api/auth/sso` | | `enabled`: whether **Sign in with Microsoft** is offered; `passwordsForAdminsOnly` |
| POST | `/api/auth/sso/exchange` | `code` | Trades the single-use code from a Microsoft sign-in (valid for a minute) for a login token, like `/api/auth/login` returns |

### Any logged-in user

| Method | Path | Body | Notes |
|---|---|---|---|
| GET | `/api/account/me` | | Name, email, role, the student or teacher id, a student's `studentStatus`, and `language` (of their emails) |
| PUT | `/api/account/language` | `language`: `en`, `az` or `ru` | The language of this user's emails. The web app saves the language picked on screen here |
| POST | `/api/account/password` | `currentPassword` (not needed after a one-time code), `newPassword` | See **Logins and passwords**. Ends every other session and returns a new `token` for this one |
| GET | `/api/account/email-settings` | | `emailEnabled` (whether the LMS sends email at all) and the kinds of email this user can get, each with `on` and `canTurnOff` |
| PUT | `/api/account/email-settings` | `off`: the kinds to turn off (may be empty) | Every kind not listed is turned back on. Login-code emails cannot be turned off |

### Admin (`ADMIN` role)

A registrar (`REGISTRAR`) may use these too, except the admin-only ones listed under **Roles** in Rules.

| Method | Path | Body / parameters | Notes |
|---|---|---|---|
| POST | `/api/students/register` | `firstName`, `lastName`, `email`, `universityNumber`, `specializationId`, `admissionYear` | Email and university number must be unused. The reply has the account's `oneTimeCode`, shown only then |
| POST | `/api/teachers/register` | `firstName`, `lastName`, `email`, `departmentId`, optional `specializationId`, `academicTitle`, `officeNumber` | The reply has the account's `oneTimeCode`, shown only then |
| GET | `/api/admin/students` | | All students |
| GET | `/api/admin/students/{id}` | | One student with details |
| GET | `/api/admin/students/{id}/enrollments` | | Every section the student is or was in, newest semester first |
| GET | `/api/admin/students/{id}/transcript` | | Read only: counts submitted sections only, oldest semester first |
| GET | `/api/admin/teachers` | | All current teachers (accounts moved to another role are left out) |
| GET | `/api/admin/teachers/{id}/feedback` | | Ratings and comments (student not shown) |
| GET | `/api/admin/departments` | | Id, code, name, version |
| GET | `/api/admin/specializations` | | With their department |
| GET | `/api/admin/users?role=&q=&page=&size=` | optional filters | Paged, by name. Role, active or not, and the student or teacher id. `q` matches name, email or university number |
| GET | `/api/admin/academic-years` | | Newest first, with the number of semesters |
| GET | `/api/admin/semesters` | | Newest first, with academic year and dates, its own `dropDeadline` and the last day to drop that applies (`dropUntil`), and its `creditLimit` |
| GET | `/api/admin/courses?q=&page=&size=` | optional filters | Paged, by code. `q` matches the code or name |
| GET | `/api/admin/course-sections?semesterId=&courseId=&teacherId=&q=&page=&size=` | optional filters | Paged, newest semester first. With status, capacity, number actively enrolled, and teachers (id and name). `teacherId` keeps that teacher's sections; `q` matches the course code or name, or `CS101-A` |
| GET | `/api/admin/course-sections/{id}` | | One section, the same fields |
| GET | `/api/admin/dashboard?semesterId=` | optional | Active students and teachers, the number of sections (not cancelled) in the semester, and the first 10 sections without a teacher and at 90% of capacity or more, with how many there are in all |
| GET | `/api/admin/buildings` | | |
| GET | `/api/admin/classrooms?buildingId=` | optional filter | |
| GET | `/api/admin/class-schedules?semesterId=&courseSectionId=&classroomId=` | optional filters | The timetable, Monday to Sunday, with room and teachers (id and name) |
| POST | `/api/admin/academic-years` | `name`, `startDate`, `endDate` | Name unique (up to 20 characters); end after start |
| PUT | `/api/admin/academic-years/{id}` | same as create | Its semesters must still fit inside the new dates. Years cannot be deleted |
| POST | `/api/admin/semesters` | `academicYearId`, `name`, `startDate`, `endDate`, optional `dropDeadline`, `creditLimit` | Inside its academic year; does not overlap another semester of that year; name unique within the year. `dropDeadline`: the last day students can drop a course themselves, between the start and end; empty for the default (`app.enrollment.drop-days` after the start). `creditLimit`: the most credits a student can take in it (1-100); empty for no limit |
| PUT | `/api/admin/semesters/{id}` | same as create | Same rules |
| DELETE | `/api/admin/semesters/{id}` | | Only a semester with no sections and no transcript rows |
| POST | `/api/admin/departments` | `code`, `name` | Code stored uppercase and must be unique. Answers `{"id": n}` |
| PUT | `/api/admin/departments/{id}` | same as create | Changes are in the audit log |
| DELETE | `/api/admin/departments/{id}` | | Only a department with no specializations, courses or teachers |
| POST | `/api/admin/specializations` | `departmentId`, `code`, `name` | Code stored uppercase and must be unique. Answers `{"id": n}` |
| PUT | `/api/admin/specializations/{id}` | same as create | Can also move it to another department. Changes are in the audit log |
| DELETE | `/api/admin/specializations/{id}` | | Only a specialization with no students, teachers, study plan or elective lists |
| POST | `/api/admin/courses` | `departmentId`, `courseCode`, `courseName`, `description`, `credits` | Code stored uppercase and must be unique; credits 0–30 |
| POST | `/api/admin/course-sections` | `courseId`, `semesterId`, `sectionCode`, optional `capacity` | New sections are `ACTIVE`; no capacity = no limit. The code must be new for that course and semester |
| POST | `/api/admin/assign-teacher` | `teacherId`, `courseSectionId` | Rejected if the teacher already has a class at those times |
| POST | `/api/admin/buildings` | `name`, optional `address` | Name must be unique |
| POST | `/api/admin/classrooms` | `buildingId`, `roomNumber`, optional `capacity`, `roomType` | Room number must be unique within the building |
| POST | `/api/admin/class-schedules` | `courseSectionId`, `classroomId`, `dayOfWeek`, `startTime`, `endTime` | See [Timetable rules](#timetable) |
| PUT | `/api/admin/courses/{id}` | same as create | Code must stay unique. Changing credits updates the GPAs that use this course. Changes to the code, name or credits are in the audit log |
| DELETE | `/api/admin/courses/{id}` | | Only a course with no sections |
| PUT | `/api/admin/course-sections/{id}` | `sectionCode`, optional `capacity`, `status` | `status`: `ACTIVE` (open), `CLOSED` (no new enrollments), `CANCELLED`. Capacity cannot go below the number enrolled. Course and semester cannot change. A cancelled section gives up its rooms and hours, and comes back only while they are free; it asks about students like [the timetable](#timetable) |
| DELETE | `/api/admin/course-sections/{id}` | | Only an empty section (see [Deleting](#deleting)) |
| DELETE | `/api/admin/course-sections/{sectionId}/teachers/{teacherId}` | | Removes a teacher from a section |
| GET | `/api/admin/course-sections/{id}/enrollments?page=&size=` | | Paged, by student name. Every enrollment, including dropped ones, with final grades |
| GET | `/api/admin/course-sections/{id}/waitlist` | | The section's waitlist, first in line first |
| DELETE | `/api/admin/course-sections/{id}/waitlist/{studentId}` | | Takes a student off the waitlist (audit log: `WAITLIST_REMOVED`) |
| GET | `/api/admin/enrollments/failed-prerequisites?page=&size=` | | Active enrollments of students who failed or left a course it requires. Not those who never took it, nor those staff let stay |
| POST | `/api/admin/enrollments/{id}/waive-prerequisites` | | The student may stay: takes them off that list (audit log: `PREREQUISITES_WAIVED`) |
| GET | `/api/admin/courses/{id}/prerequisites` | | The courses to pass before this one |
| POST | `/api/admin/courses/{id}/prerequisites` | `courseId` | Adds one. Refused: the course itself, or a circle (a course that requires this one) |
| DELETE | `/api/admin/courses/{id}/prerequisites/{courseId}` | | Takes one off |
| GET | `/api/admin/study-plans` | | Every program with the credits of its study plan (0: none yet) |
| GET | `/api/admin/study-plans/{programId}` | | One program's plan: terms, elective lists |
| POST | `/api/admin/study-plans/{programId}/items` | `year` (1-8), `season` (`FALL`, `SPRING`, `SUMMER`), and `courseId`, or `listId` with `credits` | Adds a course, or a choice from an elective list, to a term |
| DELETE | `/api/admin/study-plan-items/{id}` | | Takes a line out of the plan |
| POST | `/api/admin/study-plans/{programId}/lists` | `name` | Adds an elective list |
| DELETE | `/api/admin/elective-lists/{id}` | | Only while the plan does not use it |
| POST | `/api/admin/elective-lists/{id}/courses` | `courseId` | Adds a course to the list; `DELETE .../courses/{courseId}` takes it off |
| GET | `/api/admin/students/{id}/study-plan` | | The student's progress, as they see it |
| GET | `/api/admin/students/ready-to-graduate?page=&size=` | | Active students who have passed everything in their study plan, with their credits and how many courses they still have open |
| POST | `/api/admin/students/{id}/status` | `status` (`ACTIVE`, `ON_LEAVE`, `GRADUATED`, `WITHDRAWN`) | Changes where the student stands (see Student status) |
| POST | `/api/admin/course-sections/{id}/enrollments` | `studentId`, optional `anyway` | An admin or registrar enrolls a student, under the same rules as when students enroll themselves (open section, free seat, one section per course, no time clash). Going over the credit limit, missing a prerequisite, or repeating a course passed with C or better, answers 409 with `"code": "ENROLLMENT_LIMIT"`; `"anyway": true` enrolls regardless. A student who dropped it is reinstated instead (409). Audit log: `ENROLLED_BY_STAFF` |
| POST | `/api/admin/enrollments/{id}/drop` | | Status becomes `DROPPED`; grades, submissions and attendance are kept. The freed seat goes to the first on the waitlist |
| POST | `/api/admin/enrollments/{id}/reinstate` | | Back to `ACTIVE`, if the section has room |
| GET | `/api/admin/course-sections/{id}/exam-retakes` | | The section's exam retakes, those not graded yet first |
| POST | `/api/admin/enrollments/{id}/exam-retake` | `examAt`, `place` | Lets a student who failed take only the final exam again (see Exam retakes). Audit log: `EXAM_RETAKE_ALLOWED` |
| DELETE | `/api/admin/enrollments/{id}/exam-retake` | | Cancels a retake that has no score yet |
| DELETE | `/api/admin/enrollments/{id}/exam-retake/score` | | Admin only: takes a wrong retake score away; the final grade goes back |
| POST | `/api/admin/course-sections/{id}/reopen-grades` | `reason` (required, up to 500) | Unlocks a section whose final grades were submitted; the teacher must submit again. The reason goes into the audit log |
| PUT | `/api/admin/buildings/{id}` | `name`, optional `address` | |
| DELETE | `/api/admin/buildings/{id}` | | Only a building with no classrooms |
| PUT | `/api/admin/classrooms/{id}` | `roomNumber`, optional `capacity`, `roomType` | The building cannot change |
| DELETE | `/api/admin/classrooms/{id}` | | Only a room not used in the timetable |
| PUT | `/api/admin/class-schedules/{id}` | `classroomId`, `dayOfWeek`, `startTime`, `endTime` | Same clash checks as creating, and the same question about students when the day or time changes. The day cannot change once attendance has been taken |
| DELETE | `/api/admin/class-schedules/{id}` | | Only a class with no attendance records |
| GET | `/api/admin/exams?status=` | optional `status`: `PENDING`, `APPROVED`, `REJECTED` | Exam papers sent by teachers |
| POST | `/api/admin/exams/{id}/review` | `decision` (`APPROVED` or `REJECTED`), `comment` | A comment is required to reject |
| GET | `/api/admin/audit?sectionId=&userId=&action=&from=&to=&page=&size=` | all optional; `from`/`to` are dates (both included), `page` from 0, `size` 1–200 (default 50) | The audit log, newest first. `userId` matches who made the change or whom it was about. Read only |
| GET | `/api/admin/import/{kind}/template` | `kind`: `students`, `teachers`, `courses` or `sections` | A CSV with the columns and one example row |
| POST | `/api/admin/import/{kind}/check` | multipart `file` (CSV, up to 5 MB and 5,000 rows) | Checks the file and every row; **saves nothing**. Returns `rows`, `okRows`, `fileProblems`, `problems` (`row`, `message`) and `canImport` |
| POST | `/api/admin/import/{kind}` | multipart `file`; `?emailCodes=true` | Saves all rows in one transaction, or none (400 naming the first bad row). New students and teachers get one-time codes, returned once in `accounts`; with `emailCodes`, also emailed (`emailed` says how many) |
| GET | `/api/admin/email/outbox` | `?status=WAITING\|FAILED\|SENT`, `page`, `size` | The email outbox, newest first: recipient, kind, subject, status, tries and the last problem. Never an email's text |
| GET | `/api/admin/email/counts` | | `emailEnabled`, and how many emails are waiting, have failed, or were sent in the last day |
| GET | `/api/admin/users/{id}` | | Login account: name, email, role, active |
| POST | `/api/admin/users/{id}/deactivate` | | Blocks login; the user's tokens stop working at once, for good. You cannot deactivate yourself |
| POST | `/api/admin/users/{id}/activate` | | |
| POST | `/api/admin/users/{id}/reset-code` | | A one-time login code (`code`, `expiresAt`) for someone who forgot their password, shown only in this reply. Their old password stops working and their sessions end |
| POST | `/api/admin/users/{id}/role` | `role` (`STUDENT`, `TEACHER`, `REGISTRAR`, `ADMIN`); for a role the account never had: a new student needs `specializationId`, `admissionYear` and `universityNumber` (if the account has none), a new teacher needs `departmentId`, optional `academicTitle`, `officeNumber` | See **Changing a role** under Rules |

### Teacher (`TEACHER` role)

Teachers can only act on sections they are assigned to.

| Method | Path | Body | Notes |
|---|---|---|---|
| POST | `/api/teacher/materials` | `courseSectionId`, `title`, optional `description`, `fileUrl`, `materialType`; or a multipart form with the same fields and up to 5 `files` | See [Files](#files) |
| POST | `/api/teacher/assessments` | `courseSectionId`, `title`, `type`, `maxPoints`, `weight`, optional `description`, `dueDate` | `type`: `HOMEWORK`, `QUIZ`, `MIDTERM`, `FINAL`, `PROJECT`, `PRESENTATION`; `maxPoints` above 0; `weight` above 0, and the section's weights may not add up to more than 100 (409 says how much is left) |
| PUT | `/api/teacher/assessments/{id}` | same fields as creating, without `courseSectionId` | Replaces the details; no `dueDate` clears it. Same weight rule; `maxPoints` can't drop below a score already given |
| DELETE | `/api/teacher/assessments/{id}` | | Only while it has no work and no grades (409 otherwise) |
| PUT | `/api/teacher/materials/{id}` | `title`, optional `description`, `fileUrl`, `materialType`; as a multipart form also `files` to add and `removeFiles` (ids) | Replaces the details; files not named stay |
| DELETE | `/api/teacher/materials/{id}` | | |
| GET | `/api/teacher/sections/{id}/announcements` | | The section's announcements, newest first |
| POST | `/api/teacher/announcements` | `courseSectionId`, `title`, `text` (up to 5000 characters) | Tells the whole section: active students also get an email |
| PUT | `/api/teacher/announcements/{id}` | `title`, `text`, `version` | Any teacher of the section; sends no new email |
| DELETE | `/api/teacher/announcements/{id}` | | |
| POST | `/api/teacher/grade` | `submissionId`, `score`, `feedback`, `version`; or, for an active student who handed nothing in, `assessmentId` and `studentId` instead of `submissionId` and `version` | Score from 0 to the assessment's max points. Grading without handed-in work is for exams on paper and the like; the student can then no longer hand work in |
| DELETE | `/api/teacher/grade/{submissionId}?version=` | | Takes back a grade given without handed-in work; 409 if there is work |
| POST | `/api/teacher/assessments/{id}/scores/check` | a CSV `file` | Says what each row would do and saves nothing; see [Scores from a spreadsheet](#scores-from-a-spreadsheet) |
| POST | `/api/teacher/assessments/{id}/scores` | `scores`: a list of `submissionId`, `score`, `feedback`, `version` | Saves all of them or none; 409 when one was graded since the check |
| POST | `/api/teacher/calculate-grade` | `courseSectionId`, `studentId` | Calculates and saves the final grade |
| POST | `/api/teacher/sections/{id}/calculate-grades` | | Calculates and saves the final grade of every active student; nothing is saved unless the weights add up to exactly 100. Students do not see it until it is submitted |
| POST | `/api/teacher/sections/{id}/submit-grades` | | Calculates the final grades, locks the section and saves each student's GPA. 409 while handed-in work is ungraded (the first ten are listed) or the weights do not add up to 100 |
| POST | `/api/teacher/attendance` | `scheduleId`, `studentId`, `date`, `status`, `note` | `status`: `PRESENT`, `ABSENT`, `LATE`, `EXCUSED`. The date must fall on the class's weekday, inside its semester, and not in the future. Marking the same student, class and date again **changes** the mark. Only active students can be marked |
| POST | `/api/teacher/exams` | `courseSectionId`, `examType`, `fileUrl`; or a multipart form with the same fields and up to 5 `files` | Sent to the admin for review. Needs a file or a link |
| GET | `/api/teacher/exams` | | Your exam papers and their review status |
| GET | `/api/teacher/sections` | | Your sections: course, semester (with dates), status, your role, active students, class times (with `scheduleId`) |
| GET | `/api/teacher/sections/{id}/exam-retakes` | | Students who take the final exam again, with the score each needs to pass |
| POST | `/api/teacher/enrollments/{id}/exam-retake/score` | `score` | Once, after the exam; the final grade and GPA follow. Works although the section is locked |
| GET | `/api/teacher/sections/{id}/students` | | Everyone enrolled: name, email, university number, status, `gradeSoFar` (percent on the work graded so far) and its letter, saved final grade, `absent` of `marked` classes and `overAbsenceLimit`. Active first |
| GET | `/api/teacher/sections/{id}/assessments` | | Assessments with submitted and graded counts, the total weight and the weight left |
| GET | `/api/teacher/sections/{id}/materials` | | Posted materials, newest first |
| GET | `/api/teacher/assessments/{id}/submissions` | | Every active student with their submission (answer, link, time, late, score, feedback) or none |
| GET | `/api/teacher/attendance?scheduleId=&date=` | | The attendance list for one class meeting: each active student and their mark, if any. Same date rule as marking |
| GET | `/api/teacher/feedback` | | Your ratings from students: average, count, comments. Students' names are never shown |

### Student (`STUDENT` role)

Students can only act on sections they are enrolled in.

| Method | Path | Body | Notes |
|---|---|---|---|
| POST | `/api/student/enroll` | `courseSectionId` | Section must be `ACTIVE` and not full. 409 if the student is already in another section of the course this semester, or has a class at the same time (back-to-back is fine). An admin reinstating a dropped student is held to the same rules |
| POST | `/api/student/waitlist` | `courseSectionId` | Joins the waitlist of a full `ACTIVE` section; returns `position` (1 is next) and `waiting`. 409 if the section has free seats (enroll instead), the student is already in it or on its waitlist, was in it before (reinstate goes through an admin), or would break the one-section-per-course or clash rules. When a seat opens (a drop by the student or an admin, or more capacity), the first in line who still fits is enrolled at once and emailed; anyone who no longer fits is taken off. The enroll list shows `waitlistLength` and `myWaitlistPosition`, and `inOtherSection`: the student's other section of the same course this semester, which rules this one out |
| GET | `/api/student/waitlist` | | The waitlists the student is in, oldest first, with `position` (1 is next) and `waiting`; the dashboard lists them |
| DELETE | `/api/student/waitlist/{courseSectionId}` | | Leaves the waitlist |
| POST | `/api/student/drop` | `courseSectionId` | The student leaves the section (status `DROPPED`; grades, submissions and attendance are kept, and the audit log records it). Allowed until the semester's last day to drop (set by an admin), else `app.enrollment.drop-days` (14) days after it starts, that day included, and while grades are open. The section's teachers get an email; after that 409 and only an admin or registrar can drop them. Joining again goes through an admin (reinstate) |
| GET | `/api/student/announcements` | | For the dashboard: the 5 newest of the last 14 days, in current courses |
| GET | `/api/student/announcements/{courseSectionId}` | | A course's announcements, newest first |
| GET | `/api/student/materials/{courseSectionId}` | | |
| POST | `/api/student/submit` | `assessmentId`, `fileUrl` and/or `textAnswer`; or a multipart form with the same fields and up to 5 `files` | Only for students active in the section. One submission per assessment, with an answer (up to 100,000 characters), a link (`http://` or `https://`) or a file; see [Files](#files) and [Late work](#late-work) |
| PUT | `/api/student/submissions/{id}` | `textAnswer`, `fileUrl`, `removeFiles` (ids), `version`; or a multipart form with the same fields and added `files` | Replaces your own work and its `submittedAt`. 409 once it is graded or the due date has passed; see [Late work](#late-work) |
| GET | `/api/files/{id}` | | Downloads a file of a submission, a material or an exam paper (any role; 403 if it is not yours to open, see [Files](#files)). Ids are in what the other endpoints return |
| GET | `/api/student/grade/{courseSectionId}` | | Current grade with a per-assessment breakdown |
| GET | `/api/student/exam-retakes` | | The student's own exam retakes |
| GET | `/api/student/transcript` | | |
| GET | `/api/student/enrollments` | | Every section the student is or was in: course, credits, semester, teachers (with ids), status, final grade, the last day to drop it (`dropUntil`) and whether that is still possible today (`canDrop`) |
| GET | `/api/student/sections/open?semesterId=&q=&joinable=&page=&size=` | optional filters | Paged, newest semester first, then in the order of the student's study plan (`suggestion`: `PLANNED`, `REPEAT`, `ELECTIVE`, `LATER`, `OTHER`). ACTIVE sections with teachers, class times, seats left (`null` = no limit) and the student's own enrollment status. `q` matches the course code or name. `joinable=true` leaves out those the student could not join now (full, already in the course, time clash, passed with C or better, prerequisite missing, over the credit limit) |
| GET | `/api/student/sections/open/semesters` | | The semesters with open sections (`id`, `name`, `creditLimit`, and the student's own `credits` in it), newest first |
| GET | `/api/student/study-plan` | | The program's plan by term, each course `PASSED`, `TAKING`, `FAILED` or `TODO`, with the credits earned |
| GET | `/api/student/assessments/{courseSectionId}` | | The section's assessments (soonest due first) with ids, weights, due dates and the student's own submission: status, late, score, feedback |
| GET | `/api/student/schedule?semesterId=` | optional `semesterId` | Weekly timetable of active enrollments, Monday to Sunday: course, semester and its dates, room, building, teachers (`{id, name}`) |
| GET | `/api/student/attendance?courseSectionId=` | optional `courseSectionId` | Per section: present / late / excused / absent counts, attendance rate, `overAbsenceLimit` and `warnPercent`, every marked class (newest first) |
| POST | `/api/student/feedback` | `teacherId`, `courseSectionId`, `rating` (1–5), `comment` | One per teacher per section |

### Notifications (any logged-in user)

| Method | Path | Body / parameters | Notes |
|---|---|---|---|
| GET | `/api/notifications?page=&size=` | | Paged: your notifications, newest first, in the language of `Accept-Language` |
| GET | `/api/notifications/unread` | | `count`: the new ones (the number on the bell) |
| POST | `/api/notifications/{id}/read` | | Marks one of yours read |
| POST | `/api/notifications/read` | `upTo` | Marks yours read up to that id; one that arrived later stays new |

### Messaging (any logged-in user)

| Method | Path | Body / parameters | Notes |
|---|---|---|---|
| GET | `/api/messages/users?query=` | `query`, at least 2 characters | Find people by name or email (up to 20) |
| POST | `/api/messages/conversations` | `recipientId` | Starts a conversation, or returns the existing one |
| GET | `/api/messages/unread` | | `count`: your unread messages in all conversations (shown in the menu) |
| GET | `/api/messages/conversations?page=&size=` | | Paged: your conversations, most recent activity first, with unread counts |
| GET | `/api/messages/conversations/{id}?before=&size=` | | The newest 50 messages (or `size`), oldest of them first, and `hasOlder`. `before=<message id>` gives the ones just before it. Marks incoming ones read |
| POST | `/api/messages/conversations/{id}` | `messageText`, `fileUrl`, `assessmentId` (at least one) | `assessmentId` links a task: see "Messages" under Rules. A blocked word is refused (400) |
| GET | `/api/messages/conversations/{id}/tasks` | | The tasks you can link in this conversation |
| PUT | `/api/messages/{messageId}` | `text` | Edits your own message, only within 15 minutes of sending it (409 after) |
| DELETE | `/api/messages/{messageId}` | | Deletes your own message within 15 minutes; it shows as "Message deleted" |
| POST | `/api/messages/{messageId}/report` | `text`: the reason, optional | Reports someone else's message to the admins |

Admin only:

| Method | Path | Body / parameters | Notes |
|---|---|---|---|
| GET | `/api/admin/messages/reports?page=&size=` | | Paged: open reports, oldest first, with the message's text |
| GET | `/api/admin/messages/reports/count` | | `{"open": n}` |
| POST | `/api/admin/messages/{messageId}/remove` | `text`: the reason, required | Removes the message's content for good and closes its reports. Audited, without the text |
| POST | `/api/admin/messages/{messageId}/dismiss` | | Closes its reports, leaves the message. Audited |
| GET / POST | `/api/admin/messages/blocked-words` | POST: `text`, a word or phrase | The list of blocked words |
| DELETE | `/api/admin/messages/blocked-words/{id}` | | |

---

## Rules

### Grades
- A section's assessment weights must add up to exactly 100%, or the final grade cannot be calculated.
- Each assessment counts `score / maxPoints × weight`. Work that is missing or not graded yet counts as 0.
- Letter grades: **A** ≥ 90, **B** ≥ 80, **C** ≥ 70, **D** ≥ 60, otherwise **F**.
- GPA is weighted by credits: A = 4, B = 3, C = 2, D = 1, F = 0. Courses without a final grade are left out. When a student repeats a course, every attempt stays on the transcript, but only the better grade counts in the GPA and credits.
- **Printed transcript.** The student (Transcript page) and staff (the student's page) can open a transcript made for paper, to print or save as PDF from the browser. Staff copies have lines for a signature and stamp; a student's own copy says it is not official. The university's name at the top is the setting `app.university.name` (in `application-local.properties`, or `APP_UNIVERSITY_NAME` in the environment); empty leaves it out. In a properties file, letters outside English are written as codes, such as `\u0259`.
- **Proof of study.** From a student's page, an admin or registrar can print a one-page letter confirming that the person studies here (specialization, year of study, status), with lines for a signature and stamp. Only for active students and those on leave.
- **Submitting final grades.** A final grade counts, on the transcript, in the GPA and on the student's course list, only once the teacher has submitted the section's grades. Before that, students see their graded work so far on the course page. Dropped courses never count. The GPA saved on the student is updated when grades are submitted or reopened; reading a transcript never writes anything.
- **A submitted section is locked** (409): teachers cannot grade, mark attendance, calculate grades or create, edit or delete assessments; students cannot hand in work or enroll; admins cannot drop or reinstate students. Everyone can still read it, and teachers can still post materials. An admin can **reopen** it with a reason.

### Class results
The grading page sums up each assessment once someone is graded: average, median, highest and lowest score, and how many students are in each range. It counts graded students who are still in the section.

### Scores from a spreadsheet
On an assessment's grading page, a teacher can upload the scores of the whole class:

- **The file** is a CSV (UTF-8, comma or semicolon, up to 5 MB) with the columns `universityNumber` and `score`, and optionally `feedback`. Other columns are ignored. `8.5` and `8,5` are both read. In a downloaded file, text that a spreadsheet would run as a formula (starting with `=`, `+`, `-` or `@`) has a `'` in front; an upload takes it off again. The page offers the class list as a file to fill in.
- **It is checked first.** The preview lists new grades, changed ones (old → new) and rows with a problem: an unknown student, a student twice, a score that is not a number or is out of range. Nothing can be saved until the problems are fixed.
- **Skipped rows:** an empty score, a grade that is already the same, and students who left the section without handing anything in. An empty feedback cell keeps the feedback already there.
- **Students who handed nothing in** are graded too, as for an exam on paper. The preview says how many, because they can then no longer hand work in.
- **Then it is saved,** all of it or nothing, with the same rules and audit log entries as grading by hand. If a colleague graded one of them since the check, nothing is saved and the page offers to check again.

### Files

Students can attach files to their work, and teachers to course materials and exam papers: up to 5 files of 10 MB each, documents, spreadsheets, slides, pictures, source code or a `.zip`. The list of types is in `StoredFileService` (and `frontend/src/lib/files.ts`, for the file picker). The app does not scan files for viruses. They always download, and never open inside the LMS.

Who can open a file:

- handed-in work: the student and the teachers of the section;
- a material: the teachers and students of the section;
- an exam paper: the teacher who sent it and the admins, never a student.

The files are stored in the database (`stored_file_contents`), so they are saved and deleted together with what they belong to, and `scripts/backup.ps1` includes them; expect backups to grow with them. The limits per upload are `spring.servlet.multipart.*` in `application.properties`.

### Late work
Submissions after the due date are accepted. The response shows `submittedAt`, `dueDate` and `late: true`. Submitting exactly at the due date is on time; an assessment with no due date is never late.

Until the due date, and as long as it is not graded, a student can replace their work: the answer, the link and the files. It then counts as handed in at that moment, and the earlier version is not kept. With no due date they can until it is graded; late work cannot be replaced. If the student changes the work while a teacher is grading it, the grade is refused and the teacher is asked to reload.

### Attendance rate
(present + late) ÷ all marked classes, as a percentage with one decimal. Excused counts as not attended. A section with nothing marked yet has no rate (`null`).

### Audit log
Every change to grades (scores, feedback, final grades), attendance marks, assessments, enrollments (by staff or from the waitlist, dropped, reinstated), accounts (created, activated, deactivated, password changed or reset) and admin records (section changes, teacher assignments, deletes, exam paper reviews) is recorded: when, who, what, the section, the student or teacher it was about, and the values before and after. Passwords are never recorded. An entry is saved in the same transaction as its change, so there is never one without the other, and saving the same values again records nothing. No endpoint edits or deletes entries. Admins read it on the **Audit log** screen, or from a section's **History** link.

### Unsaved work
An answer, grade, attendance mark or message that was typed but not sent is kept in the browser tab (session storage), so visiting another page, reloading or a login running out does not lose it. It is deleted once sent, when the tab closes, and on logout. A restored grade keeps the version it started from, so it cannot overwrite a newer one unnoticed.

### Messages
- **Editing and deleting.** You can edit or delete your own message for 15 minutes after sending it (`app.messages.edit-minutes`). The other person sees "edited", or "Message deleted" in its place, so nothing changes silently.
- **Reports.** Anyone can report a message they received. Admins see open reports, with the message's text as it was when reported even if its sender has since edited or deleted it, on the **Message reports** screen, and either remove the message with a reason or dismiss the report. A removed message shows as "Message removed by an administrator". The audit log records who removed which message, whose it was and why, but not its text. Admins never see a message nobody reported.
- **Blocked words.** A message (or an edit) containing a word or phrase from the admins' list is refused, with the word named, so its sender can rephrase it. Words match whole, so "ass" never blocks "class" or "as". A trailing `*` also blocks words starting with it. Case, accents, look-alike digits and symbols ("sh1t", "@sshole"), stretched letters ("fuuuck") and spaced-out letters ("f u c k") are seen through. The migration adds a starting list of English swear words and insults; admins add the Azerbaijani, Russian and other words to block on the same screen. A word list cannot judge meaning: an insult in ordinary words still gets through, which is what reports are for.
- **Tasks in messages.** A student writing to a teacher of theirs, or a teacher writing to a student of theirs, can link one of the course's assessments with **Link a task**. The message then shows a card with the task and whether that student handed it in. **Open task** takes the teacher straight to that student's work on the grading page, shown and marked even if already graded. It takes the student to the task on their course page.
- **Kept for 6 months.** Messages older than 6 months (`app.messages.retention-months`, 0 keeps them for good) are deleted two minutes after the app starts and then every 6 hours. A message with an open report waits until an admin has dealt with it. Conversations left empty go too.

### Deleting
Deleting is refused (409) whenever something real depends on the record, and the message says what. This matters because the database deletes a section's enrollments, assessments, materials, announcements and exam papers along with the section (`ON DELETE CASCADE`). A section can only be deleted when it has no enrollments, assessments, materials, announcements, exam papers, feedback or class schedules. To stop a section that already has students, set its status to `CANCELLED`: it disappears from students' timetables, and its records are kept.

### Email notifications
Off until a mail server is set up: then nothing is queued and nothing is sent. To turn it on, add to `application-local.properties`:
```properties
app.mail.enabled=true
spring.mail.host=smtp.your-university.edu
spring.mail.port=587
spring.mail.username=...
spring.mail.password=...
spring.mail.properties.mail.smtp.auth=true
spring.mail.properties.mail.smtp.starttls.enable=true
app.mail.from=Student LMS <lms@your-university.edu>
app.mail.base-url=https://lms.your-university.edu
```
`app.mail.base-url` is the web app's address, for the links in emails. Restart the app after changing these.

**Reading the emails on this PC, without a mail server:** start the app with email on and a folder to save them in. Each email becomes a `.eml` file there, which Windows opens in Mail or Outlook; nothing is sent. From the project folder:
```powershell
$env:APP_MAIL_ENABLED = "true"; $env:APP_MAIL_SAVETO = "$PWD\mail-out"; $env:APP_MAIL_BASEURL = "http://localhost:8080"
cd src\main\resources; java -jar ..\..\..\target\student-lms-0.0.1-SNAPSHOT.jar
```
The emails are saved about a minute after the change they are about (the outbox is sent every minute) in `mail-out`, which is git-ignored. To keep it on, put `app.mail.enabled=true` and `app.mail.save-to=C:/path/to/mail-out` in `application-local.properties` instead. With Docker, the emails go to the test inbox at http://localhost:8025 instead (see "Run with Docker").

How it works:
- **The bell shows the same news without email.** Everything below except new messages (which have their own counter) and login codes is also written to the `notifications` table, in the same transaction, whether email is on or off. The bell in the top bar counts the new ones and opens the list. Turning a kind off on the Account page stops its emails only. Entries are deleted after 180 days (`app.notifications.keep-days`, 0 keeps them for good).
- **An outbox, so mail never holds up work.** An email is written to the `email_outbox` table in the same transaction as the change it is about, like the audit log: a refused change queues nothing. A background job sends waiting emails every minute. A failed send is tried again after 1, 5 and 30 minutes, then every hour, and given up a day after the email was queued. The admin's **Email** page shows what is waiting, sent and failed, and why.
- **What is sent:**
  - students: final grades available (when grades are submitted), their work graded (the first time only, not when a grade is corrected), a new assessment, a new announcement, an assessment due within 24 hours that they have not handed in (once per assessment), marked absent, too many absences in a course (see below), enrolled from a waitlist, or next in line but no longer able to enroll (with the reason);
  - teachers: final grades reopened (with the admin's reason), exam paper approved or rejected, a student left a section (dropped it, or taken out by an admin), a student's absences passed the limit;
  - admins: an exam paper waiting for approval, a reported message (once per message, without its text);
  - admins and registrars: students who failed or left a course that another of their courses requires (when final grades are submitted, or on a drop);
  - everyone: a new message, at most one email per conversation per hour;
  - login codes, only when the admin chooses to email them (Users page, new accounts, CSV import). The code is still shown on screen too.
- **Privacy:** emails say *that* something happened and link to it; they never contain a grade, a message's or announcement's text, or an admin's comment. Login-code emails lose their text once sent or given up, so the code is not kept readable.
- **Too many absences:** a student is over the limit when, after at least `app.attendance.warn-after-classes` (4) marked classes, their absences in a course are at least `app.attendance.warn-percent` (25) percent of them; late and excused do not count. The first time, they and the section's teachers get one email. Marking more classes sends nothing new; once corrections bring them back under the limit it is forgotten, and going over again warns again. The student's Attendance page shows a warning, and the teacher's student list shows each student's absences, marking those over the limit.
- **Opting out:** on the Account page, everyone can turn off each kind except login codes and what happens to their waitlist places. Deactivated accounts get no email.

### Sign in with Microsoft
Off until the university's IT department has registered the LMS in Microsoft Entra ID. They need the return address `<the web app's address>/login/oauth2/code/microsoft` (while developing: `http://localhost:5173/login/oauth2/code/microsoft`), and they give you three values for `application-local.properties`:
```properties
app.sso.enabled=true
app.sso.tenant-id=...
app.sso.client-id=...
app.sso.client-secret=...
```
The login page then shows **Sign in with Microsoft**. How it works:
- **Only existing, active accounts get in.** Signing in with Microsoft never creates an account: the admin (or an import) still decides who is a student or teacher. The first time, the account is matched by email; Microsoft's permanent id for the person is then saved (`users.external_id`) and used from then on, even if the email changes. That first match is logged as `SSO_LOGIN_LINKED`.
- **Only the university's own tenant.** Spring Security checks the token's signature, issuer (the university's tenant), audience and nonce; anyone from another tenant is refused.
- **The token never appears in an address.** After Microsoft, the browser is sent to `/login/sso` with a single-use code that works for one minute, and the web app trades it for the usual login token with one request.
- **Passwords:** once Microsoft sign-in works, `app.sso.password-login=admins` turns off password login for students and teachers (they are told to use Microsoft). Admins always keep their password as a way in if Microsoft is unavailable. A student or teacher who was waiting to choose a password after a one-time code no longer has to once they sign in with Microsoft.
- If something is wrong, the login page says why: no matching account, deactivated, another university, or already linked to a different Microsoft account.

### Logins and passwords
- **Guessing is limited.** After 5 failed logins for one email within 15 minutes, that email is blocked for 15 minutes (429), even with the right password. One IP address gets 50 failures in 15 minutes. An unknown email is as slow as a wrong password and gets the same message, so replies do not reveal which emails exist. Settings: `app.login.max-failures-per-email`, `app.login.max-failures-per-ip`, `app.login.window-minutes`.
- The counters are kept in the server's memory and reset when it restarts. That is fine for one server; with several, move them to a shared store (the database or Redis). Behind a proxy, make the app see the client's address (forwarded headers), or every login counts as one address.
- **One-time codes.** New accounts get a code instead of a password, and an admin can issue a new one for someone who forgot theirs. A code looks like `K7M2-QX9P-4TWA` (case, spaces and dashes are ignored), works once, for 24 hours, and only its hash is stored. The user logs in with it as their password.
- **A new password comes first.** After logging in with a code (or as the admin with the starting password), everything except `GET /api/account/me` and `POST /api/account/password` answers 403 `Change your password first`. The web app shows a *Choose a new password* screen.
- **Old sessions end.** Changing a password, or an admin issuing a code, makes every token issued before it invalid. Each token carries the password-change time it was issued under and must match it exactly, so even a token from the same second is refused.
- **Password rules:** 8 to 72 characters, not your email address (or the part before `@`), and not one of the most common passwords.

### Roles
- **Student** and **teacher**: their own courses and sections.
- **Admin**: everything.
- **Registrar** (office staff): the admin screens for users, departments, courses, study plans, sections, the timetable, rooms and CSV import. A registrar creates students and teachers, enrolls and drops students, assigns teachers, reads transcripts, and issues login codes to students and teachers.
- **Admin only:** the audit log, the email outbox, exam papers, message reports and blocked words, teacher ratings, reopening submitted grades, changing roles, creating or editing academic years and semesters, and deactivating or issuing codes for admin and registrar accounts. A registrar gets 403 for these, and the screens hide them.

### Changing a role
- An admin can move an account between student, teacher, registrar and admin (Users page, **Change role…**).
- **Nothing is deleted.** A student keeps their student record (grades, transcript) and a teacher keeps their teacher record (sections taught, ratings). Moving the account back picks the same record up again, so details are asked only for a role it never had.
- **Unfinished work comes first.** It is refused (409) while the account is a student enrolled in, or a teacher assigned to, a section whose grades are not submitted: drop them or assign another teacher first, or wait until the grades are submitted.
- Admins cannot change their own role, so another admin is always left to undo a mistake.
- Every session of the account ends, so the new menu and rights apply at its next login. The change is recorded in the audit log (`ROLE_CHANGED`).
- A former teacher is no longer listed or assignable as a teacher.

### Student status
- An admin or registrar sets a student **active**, **on leave**, **graduated** or **withdrawn** on the student's page.
- **Only active students can enroll,** whoever does it: joining a section or its waitlist and being reinstated are refused (409) for the others. They can still log in and see their grades and transcript.
- **Unfinished courses come first.** Leaving *active* is refused (409) while the student is enrolled in a section whose grades are not submitted. Their waitlist places are given up.
- Graduating sets the graduation year. Graduated and withdrawn students have no year of study, and only active students count as such on the dashboard.
- **Ready to graduate** (linked from the dashboard when there is anyone) lists the active students who have passed every line of their program's study plan, so staff can mark them as graduated. A program without a plan lists nobody.
- Any status can be changed back. Changes are in the audit log (`STUDENT_STATUS_CHANGED`).

### Languages

The web app, the server's messages and the emails come in English, Azerbaijani and Russian.
- **Screens:** the language buttons in the bar at the top and on the login page. The pick is remembered in the browser; without one, the browser's own language is used if it is one of the three, else English. The texts are in `frontend/src/i18n/en.json`, `az.json` and `ru.json`, one file per language with the same keys (a test checks that none is missing).
- **Server messages** (errors, import problems): the services write them in English, and they are translated on their way out by matching them against `src/main/resources/i18n/server-messages.json`, which has each message with its translations; `{0}`, `{1}` are the values filled in (a name, a number), and `words` translates values such as statuses and roles. A message not in the file is sent in English.
- **Emails** are written in each person's language: the one they last picked in the web app (saved to their account), English until they pick one. One change can so email each student of a section in their own language.

### Keyboard and screen readers
Everything works without a mouse. The first Tab stop skips the menu, opening a screen moves the focus to its heading, and a confirm question takes the focus and gives it back (Escape cancels it). The arrow keys choose an attendance status, a rating or a tab.

When adding screens: use `ConfirmButton`, `RadioButtons` and `Tabs`, which do this already. Give a table an `aria-label`, name buttons that repeat in a list with `named('Edit', title)` (or `about` on `ConfirmButton`), and give error messages `role="alert"`.

### Study plans and credits
- Each program can have a **study plan**: the courses of every term (year 1-8; fall, spring, summer) and choices such as "3 credits from Humanity", each from an elective list. Admins and registrars edit it under **Study plans**; every change is in the audit log (`STUDY_PLAN_CHANGED`).
- **My study plan** shows a student where they stand. Only submitted final grades count: D or better is passed, F is failed. A course from an elective list fills one choice; courses outside the plan are listed apart and do not count towards its credits.
- **Enroll** lists, within a semester, first the plan's courses due by then, then failed courses, electives still to choose, later courses of the plan, and the rest. A student's term is counted from their year of admission: a semester starting in August or later is fall, in June or July summer, otherwise spring.
- **Year of study** is worked out from the year of admission and goes up every August, so nobody updates it. Students see it on **My study plan** and, for each semester they can enroll in, on **Enroll**; staff see it on the student's page. It is empty before the first year begins and after the eighth. (The database column `students.year_level` is left from earlier versions and no longer used.)
- **Credit limit:** a semester has a most-credits limit (19 unless an admin changes it; it can be empty). It holds when students enroll, join a waitlist, or are next in line for a seat. Enrollments made before a limit was lowered stay.
- **Repeating:** a course passed with C or better cannot be taken again; one graded D or F can, and the better grade counts.
- **Exam retakes:** once final grades are submitted, staff can let a student who failed take only the final exam again, once per course. The section must have exactly one assessment of the type Final, and full marks in it must be enough to pass. The teacher enters the score after the exam; the better of the two exam scores counts, and the transcript shows the grade from before. Not for a student who is already taking the course again. Only active students can retake, and a student whose retake has no score yet cannot change status or role until it is graded or cancelled.
- **Prerequisites:** a course can require others, set by admins and registrars when editing the course. All of them must be passed (D or better), or be under way in an earlier semester, since students enroll before those grades are in. If such a course is failed or dropped in the end, nobody is taken out of the next one automatically: the staff dashboard says so, and **Failed prerequisites** lists these students, to drop or let stay. Someone staff enrolled despite the warning is not listed.
- **Staff** get these as a warning when they enroll a student, and may go ahead. Reinstating a dropped student warns in the same way.

### University rules and the assistant
- Admins and registrars write the **university's rules** (passing, excused absences, second exams, ...) as one text under **University rules**. Students read it on their **University rules** page, linked from the assistant. Changes are in the audit log (`UNIVERSITY_RULES_CHANGED`).
- **The assistant** is the round button in the corner of every student page. It answers questions with Claude, Anthropic's AI model: from that text, the rules this app enforces, and the student's own courses, scores, absences and exam retakes. What the texts do not say, it is told not to guess, but to send the student to the registrar's office. It changes nothing, but it can point to a page of the app, and opens it when the student asks for it (the pages are listed in `AssistantModel.PAGES`).
- **What is sent to Anthropic** with each question: the rules, those figures (no name, email or number, no feedback, no teacher's name) and the last six questions and answers. The conversation is kept only in the student's browser tab until they log out. The default model needs the API's 30-day data retention, so tell your students before turning it on.
- **Turning it on:** it is off, and only the rules are shown, until there is a key: `app.assistant.api-key` in `application-local.properties`, or `ANTHROPIC_API_KEY` in the environment or Docker's `.env`. On your own computer, `app.assistant.enabled=true` uses a sign-in instead: `ant auth login   # or set ANTHROPIC_API_KEY, ant CLI: https://platform.claude.com/docs/en/cli-sdks-libraries/cli/quickstart`.
- **Costs:** every question is a paid request. A student has 20 a day (`app.assistant.questions-per-day`; the count is in memory and starts again when the server restarts). `app.assistant.model` picks another model.

### Timetable
A new class schedule is rejected with 409 when, on the same day and at an overlapping time:
- the **room** is already booked in the same semester,
- the **section** already meets (in any room), or
- a **teacher** of the section already teaches another section in the same semester.

Back-to-back classes (one ends at 10:30, the next starts at 10:30) are fine. Assigning a teacher to a section is also rejected if it would give them two classes at once. Cancelled sections do not count.

**Students** are a question instead of a rule: when a new or moved class, or a cancelled section coming back, would give enrolled students two classes at once, the answer is 409 with `"code": "STUDENT_CLASHES"` and how many students it is. Nothing is saved. Sending the same request with `"allowStudentClashes": true` saves it.

---

## Tests

```powershell
.\mvnw.cmd test
```

Backend: 666 tests. They also run on GitHub for every push and pull request (see the badge at the top), against a fresh, empty MySQL that the migrations build. Almost all use mocks and need no database. Twenty-eight test classes need MySQL running with the settings above:
- `StudentLmsApplicationTests`, `ApiDocsTest` and `FrontendServingTest` start the whole app against `lms_db`.
- `SchemaSnapshotTest` checks that every migration is applied and that the database has exactly the tables, columns, indexes and foreign keys of `db/schema.sql`. It loads `schema.sql` into a scratch database (`lms_schema_check`) to compare and drops it afterwards.
- `ClassScheduleRepositoryDbTest`, `StudentTimetableQueriesDbTest`, `AdminCatalogServiceDbTest`, `StudentCourseServiceDbTest`, `TeacherWorkspaceDbTest`, `AdminTermDbTest`, `RoleChangeDbTest`, `RegistrarAccessTest`, `ServerLanguageTest`, `AuditDbTest`, `GradeSubmissionDbTest`, `PagingDbTest`, `VersionDbTest`, `MessageFeaturesDbTest`, `SampleDataDbTest`, `ImportDbTest`, `EmailDbTest` and `SsoDbTest` run the timetable, clash, attendance, admin, term, student, teacher, audit log, grade-submission, paging, version, import, email and Microsoft sign-in checks for real (`EmailDbTest` turns email on and uses a fake mail server, and `SsoDbTest` simulates Microsoft's replies, so neither needs the real service). Each test runs in a transaction that is rolled back, so it leaves no data behind (except `VersionDbTest`'s race of two real transactions and `ImportDbTest`, whose check always runs in its own transaction: they commit data marked with a random tag and delete it afterwards). `EnrollmentRulesDbTest` checks that a student cannot be in two sections of one course or two classes at once in a semester. `WaitlistDbTest` checks who may join a waitlist, the order, and that a drop or more capacity enrolls the first in line who still fits. `EnrollmentRaceDbTest` runs two real enrollments at the same moment for a section's last place and checks only one gets in. `AuditTransactionTest` checks that an audit entry cannot be written outside the transaction of its change, and `AuditCoverageDbTest` that every other logged action writes exactly one entry. `NotificationsTest` checks that an email cannot be queued outside a transaction and that nothing is queued or sent while email is off.
- `AnnouncementsTest` posts, reads, edits and deletes announcements over HTTP: who may do what, and what the dashboard shows.
- `ScoreSheetTest` checks and saves uploaded scores over HTTP: every kind of row, Excel's semicolons and decimal commas, and that a newer grade is never overwritten.
- `StoredFilesTest` uploads and opens files over HTTP: who may open those of student work, materials and exam papers, the limits, and that a refused file saves nothing.
- `HardeningFlowTest` runs the login and grade rules end to end over HTTP, through the real security filters: a new account's one-time code, the forced password change, old sessions ending, the login limit, and submitting, locking and reopening grades with the audit log. It also runs in a rolled-back transaction.

**Browser tests** use the whole app the way people do, in a real Chrome (needs Chrome, Node.js and MySQL; run `npm ci` in `frontend/` once):

```powershell
powershell -ExecutionPolicy Bypass -File scripts\browser-tests.ps1
```

The script builds the app, starts it on port 8082 against its own scratch database (`lms_browser_tests`) with the sample data and random passwords, runs the tests and drops the database again; `lms_db` is never touched. `-SkipBuild` uses the jar in `target\` as it is, `-Filter grades` runs only matching tests, and `-Headed` shows the browser. The tests are in `frontend/e2e`: logging in and out, a new student's one-time code, handing in, changing and grading work, final grades on the transcript, enrolling and dropping, and messages. GitHub runs them on every push against the Docker image; when one fails, the run has a report with the details to download.

Load test of enrollment at the start of a term: `powershell -ExecutionPolicy Bypass -File scripts\load-test.ps1`. It builds its own scratch database (`lms_load`), runs 2,000 students against 40 sections with Gatling, checks that no section went over capacity, and drops the database again. It is not part of `mvnw test`; results and findings are in [docs/load-test.md](docs/load-test.md).

Frontend (in `frontend/`): `npm test` runs the tests (a fake backend, no server needed), `npm run typecheck` and `npm run lint` check the code. GitHub runs these and a production build too, and also packages the jar and checks it has the web app and no secrets file.

---

## Project layout

```
src/main/java/com/educationalproject/studentlms/
  config/        security rules, error responses, clock, admin account on first start
  controller/    REST endpoints
  dto/           request and response bodies
  entity/        JPA entities (one per table)
  repository/    Spring Data repositories and custom queries
  security/      JWT creation, checking and the request filter
  service/       business logic
  util/          input checks (InputValidation, RequestParsing)
src/main/resources/db/migration/
  V1__baseline.sql ...   schema changes, applied in order by Flyway on startup
db/
  schema.sql     a readable picture of the whole schema (kept in step by SchemaSnapshotTest)
  *.sql          older hand-run changes, already part of V1
scripts/
  backup.ps1, restore-check.ps1   database backup and a restore test
  browser-tests.ps1               the browser tests, against a scratch database
frontend/src/
  api/           the API client (token, errors) and endpoint functions
  auth/          login state and the route guard
  components/    the layout (top bar, menu)
  pages/         one file per screen
  test/          test helpers: a fake backend and an app renderer
frontend/e2e/    browser tests of the whole app
```

When you change an entity, add the matching schema change as the next migration (`V2__short_description.sql`, then `V3__...`), and update `db/schema.sql` to match. Never edit a migration that has already run anywhere: Flyway stores a checksum of each one and refuses to start if an applied file changes. Take a backup before starting the app with a new migration on a database that matters.
