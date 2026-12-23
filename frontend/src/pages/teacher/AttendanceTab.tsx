import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useId, useState } from 'react'
import { useSearchParams } from 'react-router'
import { markAttendance, tkeys, useClassMeeting } from '../../api/teacherApi'
import type { ClassMeeting, TeacherSection } from '../../api/teacherTypes'
import { QueryState } from '../../components/QueryState'
import { RadioButtons } from '../../components/RadioButtons'
import { date as fmtDate, dayName, label, meetingDates, time } from '../../lib/format'
import { useDraft } from '../../lib/useDraft'
import { useNow } from '../../lib/useNow'
import { t, tn } from '../../i18n'

const STATUSES = ['PRESENT', 'LATE', 'EXCUSED', 'ABSENT'] as const

export function AttendanceTab({ section }: { section: TeacherSection }) {
  const now = useNow()
  const [params, setParams] = useSearchParams()
  if (section.classes.length === 0) return <p className="muted">{t('att.noTimes')}</p>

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
            {t('col.class')}
            <select value={slot.scheduleId} onChange={(e) => choose({ schedule: Number(e.target.value), date: '' })}>
              {section.classes.map((c) => (
                <option key={c.scheduleId} value={c.scheduleId}>{dayName(c.dayOfWeek)} {time(c.startTime)}–{time(c.endTime)}</option>
              ))}
            </select>
          </label>
        )}
        {dates.length > 0 && (
          <label>
            {t('col.date')}
            <select value={date ?? ''} onChange={(e) => choose({ date: e.target.value })}>
              {dates.map((d) => <option key={d} value={d}>{dayName(slot.dayOfWeek)} {fmtDate(d)}</option>)}
            </select>
          </label>
        )}
      </div>
      {date === null
        ? <p className="muted">{t('att.noneYet', { day: dayName(slot.dayOfWeek) })}</p>
        : <MeetingList key={`${slot.scheduleId}-${date}`} scheduleId={slot.scheduleId} date={date} />}
    </>
  )
}

function MeetingList({ scheduleId, date }: { scheduleId: number; date: string }) {
  const query = useClassMeeting(scheduleId, date)
  return (
    <QueryState query={query} empty={(d) => d.students.length === 0} emptyText={t('att.noStudents')}>
      {(m) => <Editor meeting={m} />}
    </QueryState>
  )
}

type Edit = { status: string | null; note: string }

function Editor({ meeting }: { meeting: ClassMeeting }) {
  const titleId = useId()
  const queryClient = useQueryClient()
  const saved: Record<number, Edit> = Object.fromEntries(
    meeting.students.map((s) => [s.studentId, { status: s.status, note: s.note ?? '' }]))
  const [draft, keepDraft] = useDraft<Record<string, Edit>>(`attendance.${meeting.scheduleId}.${meeting.date}`)
  // Only the students touched here, so a mark someone else saves meanwhile shows up instead of being undone.
  // Starts with marks not saved before leaving the page, for students still on the list.
  const [edits, setEdits] = useState<Record<number, Edit>>(() =>
    Object.fromEntries(Object.entries(draft ?? {}).filter(([id]) => id in saved)))
  const current = (id: number) => edits[id] ?? saved[id]
  const [saving, setSaving] = useState(false)
  const [errors, setErrors] = useState<string[]>([])
  const [done, setDone] = useState<number | null>(null)

  const differing = meeting.students.filter(({ studentId: id }) =>
    current(id).status !== saved[id].status || current(id).note.trim() !== saved[id].note.trim())
  const changed = differing.filter((s) => current(s.studentId).status !== null)
  const unsaved = Object.fromEntries(differing.map((s) => [s.studentId, current(s.studentId)]))
  const unsavedJson = JSON.stringify(unsaved)
  useEffect(() => { keepDraft(unsavedJson === '{}' ? null : JSON.parse(unsavedJson) as Record<string, Edit>) }, [unsavedJson, keepDraft])
  const unmarked = meeting.students.filter((s) => current(s.studentId).status === null).length

  const set = (id: number, patch: Partial<Edit>) => {
    setDone(null)
    setEdits((prev) => ({ ...prev, [id]: { ...(prev[id] ?? saved[id]), ...patch } }))
  }

  async function save() {
    setSaving(true)
    setErrors([])
    const failed: string[] = []
    // Rows touched but left as they were are done as well.
    const settled: Record<number, Edit> = Object.fromEntries(Object.entries(edits).filter(([id]) => !(id in unsaved)))
    for (const s of changed) {
      const e = current(s.studentId)
      try {
        await markAttendance(meeting.scheduleId, s.studentId, meeting.date, e.status!, e.note)
        settled[s.studentId] = e
      } catch (err) {
        failed.push(`${s.studentName}: ${err instanceof Error ? err.message : t('att.failed')}`)
      }
    }
    setSaving(false)
    setErrors(failed)
    setDone(changed.length - failed.length)
    await queryClient.invalidateQueries({ queryKey: tkeys.meeting(meeting.scheduleId, meeting.date) })
    // What was saved is no longer an edit, unless it was changed again while saving.
    setEdits((prev) => Object.fromEntries(Object.entries(prev).filter(([id, e]) => settled[Number(id)] !== e)))
  }

  return (
    <div className="card">
      <div className="row-between">
        <h2 className="sub" id={titleId}>{meeting.courseCode} {t('common.sectionCode', { code: meeting.sectionCode })}: {dayName(meeting.dayOfWeek)} {fmtDate(meeting.date)}, {time(meeting.startTime)}–{time(meeting.endTime)}</h2>
        <button type="button" className="link" disabled={unmarked === 0}
                onClick={() => meeting.students.filter((s) => current(s.studentId).status === null)
                  .forEach((s) => set(s.studentId, { status: 'PRESENT' }))}>
          {t('att.markRest')}
        </button>
      </div>
      {draft && unsavedJson !== '{}' && <p className="notice" role="status">{t('draft.restored')}</p>}
      <table className="register" aria-labelledby={titleId}>
        <thead><tr><th>{t('col.student')}</th><th>{t('col.status')}</th><th>{t('col.note')}</th></tr></thead>
        <tbody>
          {meeting.students.map((s) => {
            const e = current(s.studentId)
            return (
              <tr key={s.studentId}>
                <td>{s.studentName}<br /><span className="muted small">{s.universityNumber}</span></td>
                <td>
                  <RadioButtons label={t('att.statusOf', { name: s.studentName })} className="segmented" value={e.status}
                                onChange={(status) => set(s.studentId, { status })}
                                options={STATUSES.map((st) => ({
                                  value: st as string, text: label(st), className: e.status === st ? `seg on seg-${st.toLowerCase()}` : 'seg',
                                }))} />
                </td>
                <td>
                  <input aria-label={t('att.noteFor', { name: s.studentName })} placeholder={t('col.note')} value={e.note} maxLength={1000}
                         onChange={(ev) => set(s.studentId, { note: ev.target.value })} />
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
      <div className="row save-bar">
        <button type="button" disabled={saving || changed.length === 0} onClick={() => void save()}>
          {saving ? t('form.saving') : changed.length === 0 ? t('att.nothingToSave') : tn('att.saveN', changed.length)}
        </button>
        {unmarked > 0 && <span className="muted small">{t('att.unmarked', { n: unmarked })}</span>}
        {done !== null && done > 0 && errors.length === 0 && <span className="ok-text" role="status">{t('common.saved')}</span>}
      </div>
      {errors.length > 0 && (
        <div className="error" role="alert">
          {t('att.notSaved', { n: errors.length })}
          <ul className="list">{errors.map((x) => <li key={x}>{x}</li>)}</ul>
        </div>
      )}
    </div>
  )
}
