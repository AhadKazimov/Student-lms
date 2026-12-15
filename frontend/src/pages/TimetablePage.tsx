import { Link } from 'react-router'
import { useSchedule } from '../api/queries'
import type { TimetableEntry } from '../api/types'
import { QueryState } from '../components/QueryState'
import { dayIndex, dayName, minutes, time } from '../lib/format'
import { t } from '../i18n'

const WEEKDAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY']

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
                  emptyText={t('timetable.empty')}>
        {(entries) => {
          // Weekdays always show; Saturday and Sunday only when there are classes then.
          const days = [...new Set([...WEEKDAYS, ...entries.map((e) => e.dayOfWeek.toUpperCase())])]
            .sort((a, b) => dayIndex(a) - dayIndex(b))
          return (
            <div className="week">
              {days.map((day) => {
                const list = entries
                  .filter((e) => e.dayOfWeek.toUpperCase() === day)
                  .sort((a, b) => minutes(a.startTime) - minutes(b.startTime))
                return (
                  <div key={day} className="day" aria-label={dayName(day)}>
                    <h2>{dayName(day)}</h2>
                    {list.length === 0 ? <p className="muted small">{t('timetable.noClasses')}</p>
                      : list.map((e) => <ClassCard key={e.scheduleId} entry={e} />)}
                  </div>
                )
              })}
            </div>
          )
        }}
      </QueryState>
    </section>
  )
}
