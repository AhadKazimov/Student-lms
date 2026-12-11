import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { markAttendance, tkeys, useClassMeeting } from '../../api/teacherApi'
import type { ClassMeeting, TeacherSection } from '../../api/teacherTypes'
import { QueryState } from '../../components/QueryState'
import { date as fmtDate, dayName, meetingDates, time } from '../../lib/format'
import { useNow } from '../../lib/useNow'

const STATUSES = ['PRESENT', 'LATE', 'EXCUSED', 'ABSENT'] as const

export function AttendanceTab({ section }: { section: TeacherSection }) {
  const now = useNow()
  const [params, setParams] = useSearchParams()
  if (section.classes.length === 0) return <p className="muted">This section has no class times yet.</p>

  const scheduleId = Number(params.get('schedule')) || section.classes[0].scheduleId
  const slot = section.classes.find((c) => c.scheduleId === scheduleId) ?? section.classes[0]
  const dates = meetingDates(slot.dayOfWeek, section.semesterStart, section.semesterEnd, now)
  const chosen = params.get('date')
  const date = chosen && dates.includes(chosen) ? chosen : dates[0] ?? null

  const choose = (next: { schedule?: number; date?: string }) =>
    setParams({ tab: 'attendance', schedule: String(next.schedule ?? slot.scheduleId), date: next.date ?? date ?? '' }, { replace: true })

  return (
    <>
      <div className="filters">
        {section.classes.length > 1 && (
          <label>
            Class
            <select value={slot.scheduleId} onChange={(e) => choose({ schedule: Number(e.target.value), date: '' })}>
              {section.classes.map((c) => (
                <option key={c.scheduleId} value={c.scheduleId}>{dayName(c.dayOfWeek)} {time(c.startTime)}–{time(c.endTime)}</option>
              ))}
            </select>
          </label>
        )}
        {dates.length > 0 && (
          <label>
            Date
            <select value={date ?? ''} onChange={(e) => choose({ date: e.target.value })}>
              {dates.map((d) => <option key={d} value={d}>{dayName(slot.dayOfWeek)} {fmtDate(d)}</option>)}
            </select>
          </label>
        )}
      </div>
      {date === null
        ? <p className="muted">No {dayName(slot.dayOfWeek)} class has taken place yet this semester.</p>
        : <MeetingList key={`${slot.scheduleId}-${date}`} scheduleId={slot.scheduleId} date={date} />}
    </>
  )
}

function MeetingList({ scheduleId, date }: { scheduleId: number; date: string }) {
  const query = useClassMeeting(scheduleId, date)
  return (
    <QueryState query={query} empty={(d) => d.students.length === 0} emptyText="No active students in this section.">
      {(m) => <Editor meeting={m} />}
    </QueryState>
  )
}

type Edit = { status: string | null; note: string }

function Editor({ meeting }: { meeting: ClassMeeting }) {
  const queryClient = useQueryClient()
  const saved: Record<number, Edit> = Object.fromEntries(
    meeting.students.map((s) => [s.studentId, { status: s.status, note: s.note ?? '' }]))
  const [edits, setEdits] = useState<Record<number, Edit>>(saved)
  const [saving, setSaving] = useState(false)
  const [errors, setErrors] = useState<string[]>([])
  const [done, setDone] = useState<number | null>(null)

  const changed = meeting.students.filter((s) => {
    const e = edits[s.studentId]
    return e.status !== null && (e.status !== saved[s.studentId].status || e.note.trim() !== saved[s.studentId].note.trim())
  })
  const unmarked = meeting.students.filter((s) => edits[s.studentId].status === null).length

  const set = (id: number, patch: Partial<Edit>) => {
    setDone(null)
    setEdits((prev) => ({ ...prev, [id]: { ...prev[id], ...patch } }))
  }

  async function save() {
    setSaving(true)
    setErrors([])
    const failed: string[] = []
    for (const s of changed) {
      const e = edits[s.studentId]
      try {
        await markAttendance(meeting.scheduleId, s.studentId, meeting.date, e.status!, e.note)
      } catch (err) {
        failed.push(`${s.studentName}: ${err instanceof Error ? err.message : 'failed'}`)
      }
    }
    setSaving(false)
    setErrors(failed)
    setDone(changed.length - failed.length)
    await queryClient.invalidateQueries({ queryKey: tkeys.meeting(meeting.scheduleId, meeting.date) })
  }

  return (
    <div className="card">
      <div className="row-between">
        <h3>{meeting.courseCode} section {meeting.sectionCode}: {dayName(meeting.dayOfWeek)} {fmtDate(meeting.date)}, {time(meeting.startTime)}–{time(meeting.endTime)}</h3>
        <button type="button" className="link" disabled={unmarked === 0}
                onClick={() => setEdits((prev) => Object.fromEntries(Object.entries(prev).map(([k, v]) =>
                  [k, v.status === null ? { ...v, status: 'PRESENT' } : v]))) }>
          Mark unmarked as present
        </button>
      </div>
      <table className="register">
        <thead><tr><th>Student</th><th>Status</th><th>Note</th></tr></thead>
        <tbody>
          {meeting.students.map((s) => {
            const e = edits[s.studentId]
            return (
              <tr key={s.studentId}>
                <td>{s.studentName}<br /><span className="muted small">{s.universityNumber}</span></td>
                <td>
                  <div className="segmented" role="radiogroup" aria-label={`Status of ${s.studentName}`}>
                    {STATUSES.map((st) => (
                      <button key={st} type="button" role="radio" aria-checked={e.status === st}
                              className={e.status === st ? `seg on seg-${st.toLowerCase()}` : 'seg'}
                              onClick={() => set(s.studentId, { status: st })}>
                        {st.charAt(0) + st.slice(1).toLowerCase()}
                      </button>
                    ))}
                  </div>
                </td>
                <td>
                  <input aria-label={`Note for ${s.studentName}`} value={e.note} maxLength={1000}
                         onChange={(ev) => set(s.studentId, { note: ev.target.value })} />
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
      <div className="row" style={{ marginTop: '0.75rem' }}>
        <button type="button" disabled={saving || changed.length === 0} onClick={() => void save()}>
          {saving ? 'Saving…' : changed.length === 0 ? 'Nothing to save' : `Save ${changed.length} change${changed.length === 1 ? '' : 's'}`}
        </button>
        {unmarked > 0 && <span className="muted small">{unmarked} not marked yet</span>}
        {done !== null && done > 0 && errors.length === 0 && <span className="ok-text" role="status">Saved.</span>}
      </div>
      {errors.length > 0 && (
        <div className="error" role="alert">
          {errors.length} could not be saved:
          <ul className="list">{errors.map((x) => <li key={x}>{x}</li>)}</ul>
        </div>
      )}
    </div>
  )
}
