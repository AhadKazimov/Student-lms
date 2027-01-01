import { Link } from 'react-router'
import { useSchedule } from '../api/queries'
import type { TimetableEntry } from '../api/types'
import { QueryState } from '../components/QueryState'
import { WeekView } from '../components/WeekView'
import { time } from '../lib/format'
import { t } from '../i18n'

export function ClassCard({ entry }: { entry: TimetableEntry }) {
  return (
    <Link to={`/courses/${entry.courseSectionId}`} className="class-card">
      <span className="class-time">{time(entry.startTime)}–{time(entry.endTime)}</span>
      <strong>{entry.courseCode}</strong> <span className="muted">{t('common.sectionCode', { code: entry.sectionCode })}</span>
      <span>{entry.courseName}</span>
      <span className="muted">
        {t('common.roomIn', { room: entry.roomNumber, building: entry.building })}
        {entry.teachers.length > 0 && <> · {entry.teachers.map((x) => x.name).join(', ')}</>}
      </span>
    </Link>
  )
}

export function TimetablePage() {
  const query = useSchedule()
  return (
    <section>
      <h1>{t('menu.timetable')}</h1>
      <QueryState query={query} empty={(d) => d.length === 0}
                  emptyText={t('timetable.empty')} emptyAction={<Link to="/enroll">{t('courses.findSection')}</Link>}>
        {(entries) => <WeekView entries={entries} code={(e) => e.courseCode} card={(e) => <ClassCard entry={e} />} />}
      </QueryState>
    </section>
  )
}
