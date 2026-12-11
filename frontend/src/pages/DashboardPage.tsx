import { useQueries } from '@tanstack/react-query'
import { Link } from 'react-router'
import { fetchAssessments } from '../api/endpoints'
import { keys, useEnrollments, useSchedule } from '../api/queries'
import { QueryState } from '../components/QueryState'
import { useAuth } from '../auth/useAuth'
import { classesOn, latestGraded, overdue, upcomingDue, type DueItem } from '../lib/dashboard'
import { dateTime, num } from '../lib/format'
import { useNow } from '../lib/useNow'
import { ClassCard } from './TimetablePage'

export function DashboardPage() {
  const { user } = useAuth()
  const schedule = useSchedule()
  const enrollments = useEnrollments()
  const active = (enrollments.data ?? []).filter((e) => e.status === 'ACTIVE')
  const assessmentQueries = useQueries({
    queries: active.map((e) => ({
      queryKey: keys.assessments(e.courseSectionId),
      queryFn: () => fetchAssessments(e.courseSectionId),
    })),
  })
  const now = useNow()
  const items: DueItem[] = assessmentQueries.flatMap((q, i) =>
    (q.data ?? []).map((a) => ({ courseSectionId: active[i].courseSectionId, courseCode: active[i].courseCode, assessment: a })))
  const workLoading = enrollments.isPending || assessmentQueries.some((q) => q.isPending)
  const workError = enrollments.error ?? assessmentQueries.find((q) => q.error)?.error

  const due = upcomingDue(items, now)
  const late = overdue(items, now)
  const graded = latestGraded(items)

  return (
    <section>
      <h1>Welcome, {user?.firstName}</h1>

      <div className="grid-2">
        <div className="card">
          <h2>Today's classes</h2>
          <QueryState query={schedule} empty={(d) => classesOn(d, now).length === 0} emptyText="No classes today.">
            {(d) => <div className="stack">{classesOn(d, now).map((e) => <ClassCard key={e.scheduleId} entry={e} />)}</div>}
          </QueryState>
        </div>

        <div className="card">
          <h2>Due soon</h2>
          {workLoading ? <p className="muted" role="status">Loading…</p>
            : workError ? <p className="error" role="alert">{workError.message}</p>
            : (
              <>
                {late.length > 0 && (
                  <p className="notice">
                    {late.length} past due and not submitted. You can still hand it in; it will be marked late.
                  </p>
                )}
                {due.length === 0 ? <p className="muted">Nothing due.</p> : (
                  <ul className="list">
                    {due.map((i) => (
                      <li key={i.assessment.assessmentId}>
                        <Link to={`/courses/${i.courseSectionId}`}>{i.courseCode}: {i.assessment.title}</Link>
                        <span className="muted"> due {dateTime(i.assessment.dueDate)}</span>
                      </li>
                    ))}
                  </ul>
                )}
              </>
            )}
        </div>

        <div className="card">
          <h2>Latest grades</h2>
          {workLoading ? <p className="muted" role="status">Loading…</p>
            : graded.length === 0 ? <p className="muted">No graded work yet.</p>
            : (
              <ul className="list">
                {graded.map((i) => (
                  <li key={i.assessment.assessmentId}>
                    <Link to={`/courses/${i.courseSectionId}`}>{i.courseCode}: {i.assessment.title}</Link>{' '}
                    <strong>{num(i.assessment.submission!.score)} / {num(i.assessment.maxPoints)}</strong>
                  </li>
                ))}
              </ul>
            )}
        </div>
      </div>
    </section>
  )
}
