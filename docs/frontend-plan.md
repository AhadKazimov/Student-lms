# Frontend plan: student side first

**Decided:** React + TypeScript, student screens first, in a `frontend/` folder of this repository.

## How it fits together

| | During development | When finished |
|---|---|---|
| Backend | `.\mvnw.cmd spring-boot:run` on port 8080 | Same |
| Frontend | Vite dev server on port 5173, with instant reload | Built into static files and served by Spring Boot itself, so it is one app on one port |
| API calls | Vite forwards `/api/...` to port 8080, so no CORS setup is needed | Same origin, so no CORS either |

**Tools:** Vite, React, TypeScript, React Router (pages), TanStack Query (loading and caching API data), and plain CSS with variables (light and dark follow the system setting). Tests use Vitest and React Testing Library.

**Login:** `POST /api/auth/login` returns a token. The app keeps it in `sessionStorage` (cleared when the tab closes), sends it as `Authorization: Bearer ...`, and goes back to the login page on any 401. Every screen checks the role, so a teacher who logs in is told the teacher screens aren't built yet.

**Errors:** the API already returns `{"error": "message"}` with clear wording, so the app shows that message as is.

## Phase 0: backend gaps (before any screen) ✅ done

The student screens need data the API doesn't return yet. Each item gets tests like the rest of the backend.

| Endpoint | Why the screen needs it |
|---|---|
| `GET /api/account/me` | Name, email and role for the header. Login returns only email and role |
| `GET /api/student/enrollments` | "My courses": every section the student is in, with status and final grade. The timetable only shows sections that have class times |
| `GET /api/student/sections/open?semesterId=` | The enroll screen: ACTIVE sections with course, teachers, class times and seats left. Today a student can't see what to enroll in |
| `GET /api/student/assessments/{courseSectionId}` | **Blocking:** each assessment's id, type, weight, max points and due date, plus the student's submission (status, score, feedback, late). Submitting needs the assessment id, and nothing returns it today |
| Teacher ids in the timetable and section views | Feedback needs `teacherId`; the views only show names |

Still to do with Phase 3 (packaging): Spring serves `frontend/dist` as static files, and any non-`/api` path falls back to `index.html`, so that page reloads work with React Router.

## Phase 1: setup and login ✅ done
- Install Node.js LTS (`winget install OpenJS.NodeJS.LTS`), then create `frontend/` with Vite's React + TypeScript template.
- API client with the token, 401 handling and error messages; login page; a layout with header, menu and logout.
- GitHub Actions: a second job that installs, type-checks, tests and builds the frontend.

## Phase 2: student screens ✅ done

| Screen | Uses |
|---|---|
| Dashboard: today's classes, upcoming due dates, latest grades | schedule, assessments, enrollments |
| Weekly timetable (Mon–Sun grid) | `GET /api/student/schedule` |
| My courses, then a course page with tabs: Materials, Assessments, Grade | enrollments, materials, assessments, grade |
| Submit work (text answer or file link; shows late) | `POST /api/student/submit` |
| Enroll in a section (seats left, time clashes highlighted) | open sections, `POST /api/student/enroll` |
| Attendance (per-course counts, rate, every marked class) | `GET /api/student/attendance` |
| Transcript and GPA | `GET /api/student/transcript` |
| Rate a teacher (1–5, once per section) | `POST /api/student/feedback` |
| Messages (conversations, chat, find a person) | `/api/messages/...` |
| Change password | `POST /api/account/password` |

## Phase 3: polish and packaging
- Loading, empty and error states on every screen; works on a phone screen; keyboard-friendly forms.
- Maven builds the frontend and copies it into the jar, so `.\mvnw.cmd package` produces one runnable app.
- README: how to run both parts in development.

## Later
Teacher screens, then admin screens: the same pattern, reusing the layout, API client and tables.

## Not in this plan
- File uploads: submissions and materials stay as links (`fileUrl`), as the API works today.
- Live message updates: the messages screen refreshes every few seconds instead of using websockets.
