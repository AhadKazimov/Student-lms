import { useQueries } from '@tanstack/react-query'
import { CalendarDays, ClipboardCheck, GraduationCap, ListTodo } from 'lucide-react'
import { Link } from 'react-router'
import { fetchAssessments } from '../api/endpoints'
import { keys, useAttendance, useEnrollments, useMyRetakes, useMyWaitlists, useRecentAnnouncements, useSchedule, useTranscript } from '../api/queries'
import { ClassSlot } from '../components/ClassSlot'
import { DueBadge } from '../components/DueBadge'
import { StatTile } from '../components/StatTile'
import { UnreadNotice } from '../components/UnreadNotice'
import { QueryState } from '../components/QueryState'
import { useAuth } from '../auth/useAuth'
import { classesOn, latestGraded, noClassesText, overdue, upcomingDue, type DueItem } from '../lib/dashboard'
import { dateTime, num } from '../lib/format'
import { useNow } from '../lib/useNow'
import { ClassCard } from './TimetablePage'
import { t, tn } from '../i18n'

export function DashboardPage() {
  const { user } = useAuth()
  const schedule = useSchedule()
  const enrollments = useEnrollments()
  const waitlists = useMyWaitlists()
  const retakes = (useMyRetakes().data ?? []).filter((r) => r.score == null)
  const announcements = useRecentAnnouncements()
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

  const allDue = upcomingDue(items, now, Infinity)
  const due = allDue.slice(0, 5)
  const late = overdue(items, now)
  const graded = latestGraded(items)
  const attendance = useAttendance().data ?? []
  const marked = attendance.reduce((sum, s) => sum + s.total, 0)
  const attended = attendance.reduce((sum, s) => sum + s.present + s.late, 0)
  const transcript = useTranscript().data

  return (
    <section>
      <h1>{t('dash.welcome', { name: user?.firstName ?? '' })}</h1>
      <UnreadNotice />

      {retakes.map((r) => (
        <p key={r.enrollmentId} className="notice">
          <strong>{t('retake.mine', { course: `${r.courseCode} ${r.courseName}` })}</strong> {dateTime(r.examAt)}, {r.place}.
          {r.scoreToPass != null && <> {t('retake.needToPass', { score: num(r.scoreToPass), max: num(r.maxPoints) })}</>}
        </p>
      ))}

      <div className="stats">
        <StatTile icon={CalendarDays} label={t('dash.todaysClasses')} value={schedule.data ? classesOn(schedule.data, now).length : '–'} to="/timetable" />
        <StatTile icon={ListTodo} label={t('dash.toHandIn')} value={workLoading || workError ? '–' : allDue.length + late.length} to="/courses" />
        <StatTile icon={ClipboardCheck} label={t('menu.attendance')} value={marked ? `${Math.round((attended / marked) * 100)}%` : '–'} to="/attendance" />
        <StatTile icon={GraduationCap} label={t('transcript.gpa')} value={transcript?.totalCreditsCompleted ? num(transcript.cumulativeGpa) : '–'} to="/transcript" />
      </div>

      <div className="grid-2">
        <div className="card">
          <h2>{t('dash.todaysClasses')}</h2>
          <QueryState query={schedule} empty={(d) => classesOn(d, now).length === 0} emptyText={noClassesText(schedule.data ?? [], now)}>
            {(d) => <div className="stack">{classesOn(d, now).map((e) => (
              <ClassSlot key={e.scheduleId} code={e.courseCode} startTime={e.startTime} endTime={e.endTime} now={now}><ClassCard entry={e} /></ClassSlot>
            ))}</div>}
          </QueryState>
        </div>

        <div className="card">
          <h2>{t('dash.dueSoon')}</h2>
          {workLoading ? <p className="muted" role="status">{t('common.loading')}</p>
            : workError ? <p className="error" role="alert">{workError.message}</p>
            : (
              <>
                {late.length > 0 && (
                  <p className="notice">
                    {tn('dash.pastDue', late.length)}
                  </p>
                )}
                {due.length === 0 ? <p className="muted">{t('dash.nothingDue')}</p> : (
                  <ul className="rows">
                    {due.map((i) => (
                      <li key={i.assessment.assessmentId}>
                        <span>
                          <Link to={`/courses/${i.courseSectionId}`}>{i.courseCode}: {i.assessment.title}</Link>
                          <span className="muted small row-note">{dateTime(i.assessment.dueDate)}</span>
                        </span>
                        <DueBadge due={i.assessment.dueDate!} now={now} />
                      </li>
                    ))}
                  </ul>
                )}
              </>
            )}
        </div>

        {(announcements.data ?? []).length > 0 && (
          <div className="card">
            <h2>{t('tab.announcements')}</h2>
            <ul className="rows">
              {announcements.data!.map((a) => (
                <li key={a.announcementId}>
                  <span>
                    <Link to={`/courses/${a.courseSectionId}?tab=announcements`}>{a.courseCode}: {a.title}</Link>
                    <span className="muted small row-note">{dateTime(a.createdAt)}</span>
                  </span>
                </li>
              ))}
            </ul>
          </div>
        )}

        {(waitlists.data ?? []).length > 0 && (
          <div className="card">
            <h2>{t('dash.waitlists')}</h2>
            <ul className="rows">
              {waitlists.data!.map((w) => (
                <li key={w.courseSectionId}>
                  <span>
                    <Link to="/enroll?joinable=0">{w.courseCode} {t('common.sectionCode', { code: w.sectionCode })}</Link>
                    <span className="muted small row-note">{w.semester}</span>
                  </span>
                  <span className="chip">{t('dash.waitlistPlace', { n: w.position, total: w.waiting })}</span>
                </li>
              ))}
            </ul>
            <p className="muted small">{t('dash.waitlistNote')}</p>
          </div>
        )}

        <div className="card">
          <h2>{t('dash.latestGrades')}</h2>
          {workLoading ? <p className="muted" role="status">{t('common.loading')}</p>
            : graded.length === 0 ? <p className="muted">{t('dash.noGraded')}</p>
            : (
              <ul className="rows">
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
