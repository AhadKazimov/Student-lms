# Student LMS frontend

React + TypeScript app for the Student LMS API. Students and teachers each get their own menu; admins see a "not built yet" note. See the main [README](../README.md) for setup and [docs/frontend-plan.md](../docs/frontend-plan.md) for what is planned.

| Command | What it does |
|---|---|
| `npm run dev` | Dev server on http://localhost:5173; `/api` goes to the backend on 8080 |
| `npm test` | Tests with a fake backend |
| `npm run typecheck` | TypeScript check |
| `npm run lint` | Lint with oxlint |
| `npm run build` | Production build into `dist/` |

## Where things are

| Path | What |
|---|---|
| `src/api/` | `client.ts` (fetch with the token), student `endpoints.ts` and `queries.ts`, teacher `teacherApi.ts` and `teacherTypes.ts` |
| `src/pages/` | Student screens |
| `src/pages/teacher/` | Teacher screens: dashboard, sections, section tabs (students, assessments, materials, attendance), grading, exam papers, ratings |
| `src/test/` | Fake backend and test data |

Deleting an assessment or material and calculating final grades ask "Are you sure?" first. The backend has the last word on every rule (weights up to 100%, scores within max points, no deleting work that students submitted); the screens check the same things early to explain them.
