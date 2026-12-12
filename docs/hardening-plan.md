# Hardening plan: what to fix before real students use it

These are the three gaps that matter most for real use: losing data, disputes over grades, and break-ins.

## Decisions
- **Grade lock:** a section locks when its teacher submits the final grades. After that it is read-only. An admin can reopen it, and the reason goes into the audit log.
- **Forgotten passwords:** the admin issues a one-time code that is valid for 24 hours and works once. Whoever signs in with it must choose a new password before anything else. New accounts get a code the same way, so admins no longer pick or know anyone's password. No mail server is needed.

## Phase H0: schema migrations and backups ✅ done
Every later phase changes tables, so this comes first.

**Migrations with Flyway**
- `V1__baseline.sql` is today's `db/schema.sql`. It already includes the one hand-written change file.
- The existing `lms_db` is marked as already being at version 1 ("baseline on migrate"), so nothing in it is touched.
- From then on, every schema change is a new numbered file under `src/main/resources/db/migration`. The app applies those files on startup. A file that has been applied is never edited.
- `ddl-auto=validate` stays: the app still refuses to start if the tables and the code disagree.
- CI builds its database by running the migrations, instead of loading `schema.sql`. That also tests the migrations themselves.
- `db/schema.sql` is kept as a readable snapshot, and a test fails if it drifts from what the migrations produce.

**Backups**
- `scripts/backup.ps1` dumps the database with `mysqldump --single-transaction` (a consistent copy while the app runs) into a dated file and keeps the last N copies.
  - It reads the password from a temporary option file, never from the command line.
- `scripts/restore-check.ps1` loads the newest backup into a scratch database (`lms_restore_check`), compares row counts with the live database, and then drops the scratch database. A backup that has never been restored is not a backup.
- The README explains how to schedule the backup (Windows Task Scheduler) and why a copy should also be kept off this machine. You set up the schedule and the off-machine copy; neither is done for you.

## Phase H1: audit log ✅ done
A new `audit_log` table, written in the same transaction as the change it records: either both are saved or neither is. Each row holds:
- when, who (user id and role)
- the action, the record changed, and the section it belongs to
- the values before and after, as JSON
- a reason, where one is asked for

**What is logged:**
- **Grading:** a score or feedback given or changed, final grades calculated, grades submitted, a section reopened (with its reason).
- **Attendance:** a mark made or changed.
- **Assessments:** created, weight or max points changed, deleted.
- **Enrollments:** dropped or reinstated.
- **Accounts:** created, activated, deactivated, a one-time code issued, a password changed. The password itself is never logged.
- **Admin records:** deletes of courses, sections, rooms, class times and semesters, and exam paper reviews.

**Reading it:**
- `GET /api/admin/audit?sectionId=&userId=&from=&to=`, newest first, with paging.
- An **Audit log** admin screen with the same filters.
- Each section page gets a **History** link.
- No endpoint edits or deletes log rows.

## Phase H2: submitting and locking grades ✅ done
New columns on `course_sections`: `grades_submitted_at` and `grades_submitted_by`.

**Teacher: "Submit final grades"**
- It is refused while any submitted work is ungraded; the ungraded items are listed.
- It is refused unless the weights add up to 100%.
- It calculates the final grades, locks the section, and records the GPA of each student affected.

**While a section is locked:**
- Teachers cannot grade, mark attendance, or create, edit or delete assessments.
- Students cannot submit work.
- Admins cannot drop or reinstate students in it.
- Teachers can still read everything and post materials.

**Admin: "Reopen"** needs a reason, which goes into the audit log. The teacher must then submit again.

**What students see:**
- The transcript and GPA count only submitted sections. Today, unfinished courses show up with misleading grades, like the "26.1 F" earlier.
- The course page still shows "graded work so far" while a course runs.
- `GET /api/admin/students/{id}/transcript` stops saving the GPA, so reading it never writes anything. The GPA is saved when grades are submitted or a section is reopened.

## Phase H3: login and passwords ✅ done
**Limit guessing**
- After 5 failed logins for one email within 15 minutes, that email is blocked for 15 minutes. The reply is 429 with a Retry-After header.
- There is also a looser limit per IP address.
- The counters are kept in memory, which is fine for one server. The README says what to change if several servers are ever run.

**Same speed for every email**
- An unknown email takes as long as a wrong password, because the app checks the password against a dummy hash. Today a fast reply reveals which emails exist.

**One-time codes**
- `POST /api/admin/users/{id}/reset-code` returns a code once. Only its hash is stored, it expires after 24 hours, and it works once.
- It replaces the admin "reset password" endpoint.
- Creating a student or teacher returns a code in the same way, instead of taking a password.

**Must change password**
- A `users.must_change_password` flag is set by a code, and also for the existing admin, who still has `admin1234`.
- A login with the flag set only allows reading your own account and changing your password. Everything else answers 403 "Change your password first".
- The frontend shows a "Choose a new password" screen.

**Old logins stop working**
- `users.password_changed_at` is set on every change. Tokens issued before it are refused, so changing a password, or an admin issuing a code, ends every other session for that account.

**Password rules:** 8 to 72 characters as today, plus not the email address and not on a short list of very common passwords.

## Phase H4: checks ✅ done
What was added: `AuditCoverageDbTest` (one audit row for every logged action, nothing for a refused change), `HardeningFlowTest` (the rules end to end over HTTP), and a restore check of a fresh backup (27 tables, equal row counts). GitHub builds the database from the migrations alone on every push, and `SchemaSnapshotTest` compares it with `schema.sql`.
Found and fixed on the way: a token issued in the same second as a password change was still accepted (tokens now carry the change time), and the admin's New student form let the admission year be left out, which the server refuses.
- Unit and real-database tests for every rule above, plus tests that each logged action writes exactly one audit row.
- A migration test: the migrations on an empty database match `schema.sql`, and the app starts with `validate`.
- Frontend tests for submit and reopen, the audit screen, the code flow and the forced password change.
- A live check, the same way as before: the backup is restored into the scratch database and compared; a test section is submitted, reopened and checked in the log; a test account signs in with a code and must change its password. Everything the test creates is removed afterwards.
- The README and this plan get updated.

## Later
Planned in [later-plan.md](later-plan.md).
- Sign-in through the university's own accounts (single sign-on).
- Email notifications.
- Bulk import of students and courses.
- Paging on all the big lists.
- Version numbers on records, so two people editing the same thing do not overwrite each other silently.
- A load test of enrollment at the start of a term.
