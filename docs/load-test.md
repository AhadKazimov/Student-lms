# Enrollment load test (later phase L6)

The start of a term: every student logs in and tries to enroll in three sections, many of them in the same
few popular sections. Run it again before each term:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\load-test.ps1
```

It never touches the real database. The script:
1. creates the scratch database `lms_load`;
2. starts the app against it on port 8081, so Flyway builds the tables;
3. loads `load-test/seed.sql`: 2,000 students, and 40 sections of 30 places;
4. runs the Gatling simulation (`src/load/java`, Maven profile `load-test`);
5. checks the data (`load-test/verify.sql`);
6. stops the app and drops `lms_load`, also when something failed.

`-Seconds 10` squeezes everyone into 10 seconds instead of a minute. The Gatling report is in `target/gatling`.

**What has to hold:**
- every enrollment answers 200 (enrolled) or 409 "This course section is full", and no request fails;
- 95% of enrollments answer within 500 ms;
- afterwards, no section is over capacity and nobody is enrolled twice.

Each student picks three different sections. Each pick is one of 5 popular sections 60% of the time. That
makes 6,000 enrollment attempts for 1,200 places, so most attempts are refused as full.

## Results (12 December 2026)

Everything ran on one Windows PC with 16 cores: the app, MySQL 8 and Gatling. The app used its default
settings: 10 database connections and BCrypt strength 10.

### The planned scenario: 2,000 students within one minute: passed

| | Requests | Median | 95th percentile | 99th percentile | Max | Failed |
|---|---|---|---|---|---|---|
| Enroll | 6,000 | 13 ms | 34 ms | 294 ms | 497 ms | 0 |
| Log in | 2,000 | 75 ms | 117 ms | 560 ms | 935 ms | 0 |

- All 1,200 places were taken, and all 40 sections filled up.
- No section went over capacity, and nobody was enrolled twice.
- Logins take most of their time checking the password hash, which is slow on purpose.

### Everyone within 10 seconds: correct after the fix, but slow on this PC

That is 200 logins a second.
- After the fix below, every request succeeded and every section stayed within capacity.
- The 95th percentile was about 10 s, with the default 10 database connections.

**Why it is slow:**
- A login keeps its database connection while it checks the password hash. The app keeps a connection for the
  whole request (Spring's "open session in view"). So 10 connections allow about 140 logins a second.
- With 30 connections (`spring.datasource.hikari.maximum-pool-size=30`), the 95th percentile dropped to about
  6 s. The limit is then the processor: 200 hashes a second need about 14 cores, and Gatling and MySQL were
  running on the same machine.
- A real server, with Gatling on another machine, would do better.

The planned scenario does not need more connections, so the default stays at 10. Before a term where everyone
is expected at exactly the same moment, raise the pool size (MySQL allows 151 connections by default), run on
more cores, or run the test with `-Seconds` set to what is expected.

## What the test found and what changed

**Sections went over capacity.** The first 10-second run ended with 4 sections holding 31 students for
30 places.

*Why:*
- Enrolling locks the section row and then counts its students.
- MySQL's default isolation (REPEATABLE READ) reads from a snapshot taken at the transaction's first read.
  Here that is loading the student, which happens before the lock.
- So a request that waited for the lock counted the students as they were before it waited. It missed the
  ones enrolled meanwhile.
- The one-minute run never showed it, because requests rarely had to wait for each other.

*Fix:* enrolling, reinstating a dropped student, and editing a section's capacity now run at READ COMMITTED.
After the lock, the count sees everything committed before it.

*Test:* `EnrollmentRaceDbTest` reproduces the race step by step with two real transactions. It fails without
the fix and passes with it.

**First attempt:** counting with a locking read (`SELECT ... FOR SHARE`) instead. It also fixed the count,
but under the burst it caused 4 MySQL deadlocks, which surfaced as 500 errors. The cause is that the locking
read also locks the index gaps beside the section's rows, which clash with inserts into neighbouring
sections. READ COMMITTED takes no such locks.

## Not covered
- Spreading the logins out (for example a queue or a waiting page), and network latency: everything ran
  on one machine.
- Other actions at the start of a term, such as opening the timetable or the course pages, are not part of
  the scenario.
