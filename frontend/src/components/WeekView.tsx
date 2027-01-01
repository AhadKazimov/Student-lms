import { useState, type ReactNode } from 'react'
import { ClassSlot } from './ClassSlot'
import { apiDay, dayIndex, dayName, isoDate, minutes } from '../lib/format'
import { currentSemester } from '../lib/semesters'
import { useNow } from '../lib/useNow'
import { t } from '../i18n'

const WEEKDAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY']

export interface WeekEntry {
  scheduleId: number
  dayOfWeek: string
  startTime: string
  endTime: string
  semester: string
  semesterStart?: string | null
  semesterEnd?: string | null
}

/**
 * A week of classes, a column per day. One semester at a time: classes of two semesters never meet in the same week.
 * It opens on the semester running now, else the next one.
 */
export function WeekView<T extends WeekEntry>({ entries, code, card }: { entries: T[]; code: (entry: T) => string; card: (entry: T) => ReactNode }) {
  const now = useNow()
  const today = isoDate(now)
  const [chosen, setChosen] = useState<string | null>(null)
  const semesters = [...new Map(entries.map((e) =>
    [e.semester, { name: e.semester, startDate: e.semesterStart ?? null, endDate: e.semesterEnd ?? null }])).values()]
    .sort((a, b) => (a.startDate ?? '').localeCompare(b.startDate ?? ''))
  // The newest is the fallback when every semester is over.
  const semester = semesters.find((s) => s.name === chosen)?.name ?? currentSemester([...semesters].reverse(), today)?.name
  const running = semesters.find((s) => s.name === semester)
  // Today is marked only in a semester that is on: another one's Monday is not this Monday.
  const todayName = (running?.startDate ?? today) <= today && (running?.endDate ?? today) >= today ? apiDay(now) : null
  const shown = entries.filter((e) => e.semester === semester)
  // Weekdays always show; Saturday and Sunday only when there are classes then.
  const days = [...new Set([...WEEKDAYS, ...shown.map((e) => e.dayOfWeek.toUpperCase())])]
    .sort((a, b) => dayIndex(a) - dayIndex(b))
  return (
    <>
      {semesters.length > 1 ? (
        <div className="filters">
          <label>{t('field.semester')}
            <select value={semester} onChange={(e) => setChosen(e.target.value)}>
              {semesters.map((s) => <option key={s.name}>{s.name}</option>)}
            </select>
          </label>
        </div>
      ) : <p className="muted">{semester}</p>}
      <div className="week">
        {days.map((day) => {
          const list = shown
            .filter((e) => e.dayOfWeek.toUpperCase() === day)
            .sort((a, b) => minutes(a.startTime) - minutes(b.startTime))
          return (
            <div key={day} className={day === todayName ? 'day today' : 'day'} role="group" aria-label={dayName(day)}>
              <h2>{dayName(day)}{day === todayName && <> <span className="chip">{t('due.today')}</span></>}</h2>
              {list.length === 0 ? <p className="muted small">{t('timetable.noClasses')}</p>
                : list.map((e) => (
                  <ClassSlot key={e.scheduleId} code={code(e)} startTime={e.startTime} endTime={e.endTime} now={day === todayName ? now : undefined}>{card(e)}</ClassSlot>
                ))}
            </div>
          )
        })}
      </div>
    </>
  )
}
