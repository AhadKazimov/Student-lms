import { useQueries } from '@tanstack/react-query'
import { BookOpen, CalendarDays, PenLine, Users } from 'lucide-react'
import { Link } from 'react-router'
import { fetchSectionAssessments, tkeys, useTeacherSections } from '../../api/teacherApi'
import { ClassSlot } from '../../components/ClassSlot'
import { StatTile } from '../../components/StatTile'
import { UnreadNotice } from '../../components/UnreadNotice'
import { QueryState } from '../../components/QueryState'
import { useAuth } from '../../auth/useAuth'
import { classesOn, noClassesText } from '../../lib/dashboard'
import { isoDate, time } from '../../lib/format'
import { useNow } from '../../lib/useNow'
import { currentSemester } from '../../lib/semesters'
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

  const todayIso = isoDate(now)
  const classes = active.flatMap((s) => s.classes.map((c) => ({ ...c, courseSectionId: s.courseSectionId, courseCode: s.courseCode,
    sectionCode: s.sectionCode, semesterStart: s.semesterStart, semesterEnd: s.semesterEnd })))
  const todays = classesOn(classes, now)

  const toGrade = assessmentQueries.flatMap((q, i) => (q.data?.assessments ?? [])
    .filter((a) => a.submitted > a.graded)
    .map((a) => ({ section: active[i], a })))
  const workLoading = sections.isPending || assessmentQueries.some((q) => q.isPending)

  const waiting = toGrade.reduce((sum, { a }) => sum + a.submitted - a.graded, 0)
  // The numbers are of the semester running now (or the next one): last year's students are not this teacher's any more.
  const semester = currentSemester(active.map((s) => ({ name: s.semester, startDate: s.semesterStart ?? null, endDate: s.semesterEnd ?? null })), todayIso)?.name
  const running = active.filter((s) => s.semester === semester)

  return (
    <section>
      <h1>{t('dash.welcome', { name: user?.firstName ?? '' })}</h1>
      <UnreadNotice />
      <div className="stats">
        <StatTile icon={CalendarDays} label={t('dash.todaysClasses')} value={sections.data ? todays.length : '–'} to="/timetable" />
        <StatTile icon={PenLine} label={t('tdash.toGradeTitle')} value={workLoading ? '–' : waiting} />
        <StatTile icon={BookOpen} label={t('menu.mySections')} value={sections.data ? running.length : '–'} note={semester} to="/sections" />
        <StatTile icon={Users} label={t('tab.students')} value={sections.data ? running.reduce((sum, s) => sum + s.activeStudents, 0) : '–'} note={semester} />
      </div>
      <div className="grid-2">
        <div className="card">
          <h2>{t('dash.todaysClasses')}</h2>
          <QueryState query={sections} empty={() => todays.length === 0} emptyText={noClassesText(classes, now)}>
            {() => (
              <div className="stack">
                {todays.map((c) => (
                  <ClassSlot key={c.scheduleId} code={c.courseCode} startTime={c.startTime} endTime={c.endTime} now={now}>
                    <div className="class-card">
                      <span className="class-time">{time(c.startTime)}–{time(c.endTime)}</span>
                      <span><strong>{c.courseCode}</strong> <span className="muted">{t('common.sectionCode', { code: c.sectionCode })}, {t('common.room', { room: c.roomNumber })}</span></span>
                      <Link to={`/sections/${c.courseSectionId}?tab=attendance&schedule=${c.scheduleId}&date=${todayIso}`}>
                        {t('tdash.takeAttendance')}
                      </Link>
                    </div>
                  </ClassSlot>
                ))}
              </div>
            )}
          </QueryState>
        </div>
        <div className="card">
          <h2>{t('tdash.toGradeTitle')}</h2>
          {workLoading ? <p className="muted" role="status">{t('common.loading')}</p>
            : toGrade.length === 0 ? <p className="muted">{t('tdash.nothingToGrade')}</p> : (
              <ul className="rows">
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
              <ul className="rows">
                {list.map((s) => (
                  <li key={s.courseSectionId}>
                    <span>
                      <Link to={`/sections/${s.courseSectionId}`}>{s.courseCode} {t('common.sectionCode', { code: s.sectionCode })}</Link>
                      <span className="muted small row-note">{s.semester}</span>
                    </span>
                    <span className="muted small">{tn('common.students', s.activeStudents)}</span>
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
