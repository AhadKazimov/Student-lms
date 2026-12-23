import { useQueries } from '@tanstack/react-query'
import { Link } from 'react-router'
import { fetchSectionAssessments, tkeys, useTeacherSections } from '../../api/teacherApi'
import { UnreadNotice } from '../../components/UnreadNotice'
import { QueryState } from '../../components/QueryState'
import { useAuth } from '../../auth/useAuth'
import { apiDay, isoDate, minutes, time } from '../../lib/format'
import { useNow } from '../../lib/useNow'
import { t, tn } from '../../i18n'

export function TeacherDashboard() {
  const { user } = useAuth()
  const now = useNow()
  const sections = useTeacherSections()
  const active = (sections.data ?? []).filter((s) => s.status !== 'CANCELLED')
  const assessmentQueries = useQueries({
    queries: active.map((s) => ({
      queryKey: tkeys.assessments(s.courseSectionId),
      queryFn: () => fetchSectionAssessments(s.courseSectionId),
    })),
  })

  const today = apiDay(now)
  const todayIso = isoDate(now)
  const todays = active
    .filter((s) => (!s.semesterStart || s.semesterStart <= todayIso) && (!s.semesterEnd || s.semesterEnd >= todayIso))
    .flatMap((s) => s.classes.filter((c) => c.dayOfWeek.toUpperCase() === today).map((c) => ({ s, c })))
    .sort((a, b) => minutes(a.c.startTime) - minutes(b.c.startTime))

  const toGrade = assessmentQueries.flatMap((q, i) => (q.data?.assessments ?? [])
    .filter((a) => a.submitted > a.graded)
    .map((a) => ({ section: active[i], a })))
  const workLoading = sections.isPending || assessmentQueries.some((q) => q.isPending)

  return (
    <section>
      <h1>{t('dash.welcome', { name: user?.firstName ?? '' })}</h1>
      <UnreadNotice />
      <div className="grid-2">
        <div className="card">
          <h2>{t('dash.todaysClasses')}</h2>
          <QueryState query={sections} empty={() => todays.length === 0} emptyText={t('dash.noClassesToday')}>
            {() => (
              <ul className="list">
                {todays.map(({ s, c }) => (
                  <li key={c.scheduleId}>
                    <strong>{time(c.startTime)}–{time(c.endTime)}</strong> {s.courseCode} {t('common.sectionCode', { code: s.sectionCode })}, {t('common.room', { room: c.roomNumber })}{' '}
                    <Link to={`/sections/${s.courseSectionId}?tab=attendance&schedule=${c.scheduleId}&date=${todayIso}`}>
                      {t('tdash.takeAttendance')}
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </QueryState>
        </div>
        <div className="card">
          <h2>{t('tdash.toGradeTitle')}</h2>
          {workLoading ? <p className="muted" role="status">{t('common.loading')}</p>
            : toGrade.length === 0 ? <p className="muted">{t('tdash.nothingToGrade')}</p> : (
              <ul className="list">
                {toGrade.map(({ section, a }) => (
                  <li key={a.assessmentId}>
                    <Link to={`/grading/${a.assessmentId}`}>{section.courseCode}: {a.title}</Link>{' '}
                    <span className="status status-submitted">{t('tdash.toGrade', { n: a.submitted - a.graded })}</span>
                  </li>
                ))}
              </ul>
            )}
        </div>
        <div className="card">
          <h2>{t('menu.mySections')}</h2>
          <QueryState query={sections} empty={(d) => d.length === 0} emptyText={t('tsec.empty')}>
            {(list) => (
              <ul className="list">
                {list.map((s) => (
                  <li key={s.courseSectionId}>
                    <Link to={`/sections/${s.courseSectionId}`}>{s.courseCode} {t('common.sectionCode', { code: s.sectionCode })}</Link>
                    <span className="muted"> {s.semester} · {tn('common.students', s.activeStudents)}</span>
                  </li>
                ))}
              </ul>
            )}
          </QueryState>
        </div>
      </div>
    </section>
  )
}
