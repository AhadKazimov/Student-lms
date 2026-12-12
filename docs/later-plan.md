# Plan: the "Later" items

The six items left over from the hardening plan, in the order they should be built. Each phase works the
same way as before: back up first when a migration is involved, build it, test it (unit, real MySQL and
screen tests), update the README, commit, push, and check that the GitHub run passes.

Choices already made:
- **Single sign-on:** Microsoft Entra ID (OpenID Connect).
- **Email:** standard SMTP. The real server's settings are filled in later; while developing, mail goes to a
  test inbox on this PC, so nothing real is sent.
- **Bulk import:** CSV files.

The order matters:
- Paging comes first, because import can add thousands of records and the lists must be able to cope.
- Version numbers come before import and email, which both change records.
- Email comes before single sign-on, so new and imported accounts can be sent their codes.

| Phase | What | Migration |
|---|---|---|
| L1 | Paging on the big lists | none |
| L2 | Version numbers on edited records | V5 |
| L3 | Bulk import (CSV) | none |
| L4 | Email notifications | V6 |
| L5 | Single sign-on with Microsoft | V7 |
| L6 | Load test of enrollment | none |

---

## Phase L1: paging on the big lists ✅ done
What changed from the plan:
- **Class times stay whole.** A timetable is drawn as one week, so the class times of a semester (or a room or a
  section) still come in one reply.
- **New endpoints for screens that used to load whole lists:** one section by id, and a dashboard endpoint
  that counts on the server.
- **Dropdowns became search pickers:** the audit filters, and the course and section choices in forms. They
  type-to-search instead of listing every record.
- **The Enroll page** searches by course code or name on the server, newest semester first. Its semester
  dropdown and searching by teacher name are gone, because they needed every section loaded at once.
Today every list endpoint returns everything. Only the audit log and the "find a person" search for messages are
paged.

- **Paged** (they grow with every student or term):
  - admin users, courses, sections and class times;
  - a section's enrollments;
  - the open sections a student can join;
  - conversations, and the messages in a conversation.
- **Stay whole** (small, and used to fill dropdowns): departments, specializations, academic years, semesters,
  buildings, rooms.
- **Reply shape:** one shape for all, as the audit log already uses: `{ items, page, size, total }`.
  - Parameters `page` (from 0) and `size` (default 50, at most 200).
  - Sorting is always fixed and complete, so no row appears twice or goes missing between pages.
  - Out-of-range values get 400.
- **Messages** load the newest 50 first, with "Show older" going back by message id. Paging by number would
  skip or repeat messages while new ones arrive.
- **Searching and filtering** stay on the server and apply before paging, so a search finds matches on every
  page, not just the first.
- **Screens:** one shared pager (Previous / Next, "51–100 of 1,240"). The page number goes in the address,
  so Back and links keep the page.
- **API change:** the frontend and backend change together in one commit. The API docs show the new shape.
- **Tests:** paging queries against MySQL (stable order, last page, empty page, limits), plus the pager on
  the screens.

## Phase L2: version numbers on edited records ✅ done
What changed from the plan:
- **Users** got the version column (JPA refuses two simultaneous writes of an account), but no screen edits a
  user as a form: deactivating and issuing a code are single actions, so they don't send a version.
- **Grading answers with the new version.** The grading screen stays open after a save, so its next change
  starts from the version its own save made.
- **The version is checked first**, before the other rules of an edit.

Today, if two people edit the same thing, the one who saves last silently overwrites the other.

- **Migration V5** adds `version int NOT NULL DEFAULT 0` to the records people edit:
  - courses, sections, buildings, rooms, class times;
  - academic years, semesters;
  - assessments, materials;
  - users;
  - submissions (grades).

  JPA's `@Version` raises it on every change.
- **Saving needs the version:** every view includes `version`, and every edit (the `PUT` endpoints and
  grading) has to send back the version it started from.
  - If the record changed since, the reply is **409** "Someone else changed this since you opened it. Reload
    to see their change."
  - The same 409 applies when two saves race each other in the same instant.
- **Grading:** two teachers of one section grading the same submission can no longer overwrite each other.
- **Screens:**
  - forms keep the version they loaded;
  - on a 409 they show the message with a **Reload** button, and nothing typed is thrown away;
  - lists refresh after every save.
- **Enrollment** keeps its row lock (the capacity check). That lock solves a different problem and stays.
- **Tests:**
  - a stale version is refused for each kind of record;
  - two transactions saving at once: exactly one wins;
  - the screens' 409 handling.

## Phase L3: bulk import (CSV) ✅ done
What changed from the plan:
- **The report lists the rows with problems** and counts the OK ones, instead of a line for every row: a
  5,000-row file would otherwise mean 5,000 lines of "OK". A row shows its first problem.
- **The check really creates each row and then rolls everything back.** So it applies exactly the rules of
  adding a record by hand, including against rows earlier in the same file.
- **Lookups are a little forgiving:** specialization by name or code, department by code or name, all ignoring
  letter case. A name that matches two records is refused as ambiguous.
- **Codes for many accounts** are hashed in parallel (each code needs two slow BCrypt hashes), and only after
  every row has been saved.
- **Sections:** a section with the same course, semester and code as an existing one is refused (adding one by
  hand still allows it).

- **What can be imported:** students, teachers, courses and sections.
  - Each kind has fixed columns and a template to download.
  - Rows name related records by their codes, not by database ids: department code, specialization name,
    course code, semester name.
  - Courses are imported before the sections that use them.
- **Two steps:**
  1. **Check:** upload the file. Nothing is saved yet; the reply is a report for every row, either OK or
     its problems, for example "row 14: email already used" or "row 20: unknown course CS999". Problems
     within the file are caught too, such as the same email twice.
  2. **Import:** only possible when every row is OK. All rows are saved in one transaction, so either all
     of them go in or none do.
- **Limits:**
  - files up to 5 MB and 5,000 rows;
  - UTF-8, with or without the byte-order mark Excel adds;
  - comma or semicolon as separator (Excel in some languages saves with semicolons);
  - quoted fields with commas or line breaks inside.

  Parsing uses Apache Commons CSV, a small and widely used library. A hand-written parser would get quoting wrong.
- **New accounts get one-time codes,** as when created one by one.
  - After the import, the admin downloads a list of names, emails and codes once, to hand out.
  - The screen warns that this file contains login codes and should be deleted after use.
  - After L4, emailing the codes becomes an option instead.
- **Audit:** one `IMPORT` entry (kind, file name, row count), plus the usual entry for each account created.
- **Screen:** a new admin **Import** page: choose the kind, download the template, upload, read the report,
  then import.
- **Tests:**
  - the parser: separators, byte-order mark, quotes, empty lines;
  - each kind's row checks;
  - all-or-nothing, against MySQL;
  - the import screen.

## Phase L4: email notifications ✅ done
What was built differs from the plan below in a few places:
- Retries: after 1, 5 and 30 minutes, then every hour; given up a day after the email was queued.
- Emails about an exam paper say approved or rejected but not the admin's comment (it is on the Exams page),
  like grades and messages.
- Login codes are emailed only when the admin chooses to, from the Users page (an extra **Email login code**
  button, and a choice in the New student and New teacher forms) or the CSV import (a checkbox). These
  choices appear only while email is on.
- The admin's **Email** page lists the outbox (waiting, sent, failed and why) without the emails' text.
- Deactivated accounts get no email. A student absent twice from the same class gets one email, not two.
- Not tried against a real mail server or Mailpit here: the tests use a fake mail server.

- **Sending:** standard SMTP (`spring-boot-starter-mail`). The server, port, user and sender address are
  settings, and the password stays out of git, like the database password.
  - With email turned off (the default until it's configured), nothing is sent and nothing breaks.
  - For local testing: Mailpit, a free test inbox that runs on this PC. Everything sent shows up in its web
    page and nothing leaves the computer. You install it yourself; the README will say how.
- **An outbox, so mail never blocks work:**
  - Migration V6 adds `email_outbox`. An email is written to it in the same transaction as the change it is
    about, like the audit log.
  - A background job sends waiting emails every minute.
  - A failure is retried later (after 1, 5, 30 minutes…) and gives up after a day. The admin can see what
    failed.
  - Grading never fails because the mail server is down.
- **What is sent:**
  - **Account emails, always sent:** a one-time code for a new or imported account, or from an admin.
    Sending it by email is a choice the admin makes when issuing it. The code is still shown on screen too.
  - **Students:** final grades are available (when grades are submitted), a new assessment, an assessment
    due within 24 hours that they haven't handed in, attendance marked absent.
  - **Teachers:** grades reopened (with the admin's reason), exam paper approved or rejected.
  - **Everyone:** a new message. At most one email per conversation per hour, so a long chat doesn't
    flood the inbox.
- **Privacy:** emails say *that* something happened and link to it; they never contain the grade itself or
  the message text.
- **Opting out:** on the Account page, each kind except account emails can be turned off. Migration V6 also
  adds the settings for that.
- **Tests:**
  - the outbox is written in the change's transaction and not at all for a refused change;
  - retries and giving up;
  - opting out;
  - the content, using a fake mail sender, so tests never need a mail server.

## Phase L5: single sign-on with Microsoft (Entra ID) ✅ done
What was built differs from the plan below in a few places:
- The Microsoft addresses are written out from the tenant id instead of discovered, so the app starts
  without reaching Microsoft.
- A student or teacher who still had to choose a password (after a one-time code) no longer has to once
  they sign in with Microsoft. Admins keep the forced change, which may guard a default password.
- With password login for admins only, a student's or teacher's one-time code is refused without being used up.
- The tests simulate Microsoft at the point after Spring Security has checked the token (the claims), plus
  the start of the sign-in and a forged return over HTTP. A real sign-in still needs IT's app registration.

- **What the IT department has to provide:** an app registration in the university's Entra ID with the
  LMS's return address, which gives three values: the tenant id, a client id and a client secret.
  - The secret stays out of git.
  - Until these exist, the button is hidden. Nothing changes for anyone.
- **The login flow:**
  1. The login page gets **Sign in with Microsoft**.
  2. The backend handles the standard OpenID Connect flow (`spring-boot-starter-oauth2-client`).
  3. On return, it issues its own token, the same kind as today.
  4. The token is not put in the address. The frontend receives a short-lived single-use exchange code
     and trades it for the token with one request, so the token never shows up in browser history or
     server logs.
- **Who gets in:**
  - Only accounts that already exist and are active. Signing in with Microsoft never creates an account;
    the admin (or import) still decides who is a student or teacher.
  - The first time, the account is matched by email. Migration V7 then saves Microsoft's permanent user id
    (`users.external_id`), which is used from then on, even if the email changes.
  - Only people from the university's own tenant are accepted, not any Microsoft account.
- **Passwords afterwards:**
  - A setting can turn off password login for students and teachers once SSO is working.
  - The admin always keeps password login as a way in if Microsoft is unavailable.
  - The forced password change and one-time codes keep working for anyone who still uses a password.
- **Audit:** `SSO_LOGIN_LINKED` the first time an account is matched.
- **Tests:**
  - the callback with simulated Microsoft replies (Spring Security's test support): a matching account, an
    unknown email, a deactivated account, another tenant, an already-linked account;
  - the exchange code works once and expires quickly.

  A real sign-in can only be tried once IT has made the app registration.

## Phase L6: load test of enrollment at the start of a term ✅ done
Results and the change they led to are in [load-test.md](load-test.md). In short:
- The planned minute passed easily: the 95th percentile was 34 ms for enrollments and 117 ms for logins.
- Squeezing everyone into 10 seconds put 4 sections over capacity, a snapshot-read race. Enrolling,
  reinstating and capacity edits now run at READ COMMITTED, with a regression test.
- Under that burst, logins are limited by password hashing and the 10-connection pool on one PC.

- **Tool:** Gatling, run through Maven, so the test lives in the repository and needs nothing installed.
- **Never against the real database:** the test builds a scratch database `lms_load` from the migrations,
  fills it with test data, runs the app against it, and drops it afterwards.
- **The scenario:**
  - 2,000 students and 40 sections of 30 places each;
  - everyone logs in and tries to enroll in three sections within one minute;
  - many of them go for the same popular sections.
- **What has to hold:**
  - no section ends up over capacity;
  - nobody is enrolled twice;
  - every refused enrollment gets a clear 409 "section full", and there are no 500s;
  - 95% of enrollment requests answer within half a second.
- **Logins:** they are measured separately. Password checking (BCrypt) is deliberately slow, so 2,000
  logins in a minute is its own question. The per-address login limit only counts failed logins, so it
  doesn't get in the way.
- **Results** go into `docs/load-test.md`: the numbers, and any change made because of them (for example
  the database connection pool size or an index). The test is kept so it can be run again before each term.
