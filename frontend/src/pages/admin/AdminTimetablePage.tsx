import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { admin, useClassrooms, useSchedules, useSemesters, useWrite } from '../../api/adminApi'
import type { Schedule } from '../../api/adminTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SearchPicker } from '../../components/SearchPicker'
import { SimpleForm, type Values } from '../../components/SimpleForm'
import { dayName, isoDate, minutes, time } from '../../lib/format'
import { useNow } from '../../lib/useNow'
import { currentSemester } from '../../lib/semesters'

const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']

export function AdminTimetablePage() {
  const today = isoDate(useNow())
  const [params, setParams] = useSearchParams()
  const semesters = useSemesters()
  const fallback = semesters.data ? currentSemester(semesters.data, today)?.id : undefined
  const semesterId = Number(params.get('semester')) || fallback || null
  const room = Number(params.get('room')) || null
  const teacher = Number(params.get('teacher')) || null
  const schedules = useSchedules(semesterId, null)
  const rooms = useClassrooms()
  const [editing, setEditing] = useState<Schedule | 'new' | null>(null)

  const save = useWrite((v: Values) => {
    const body = { courseSectionId: Number(v.courseSectionId), classroomId: Number(v.classroomId), dayOfWeek: v.dayOfWeek,
                   startTime: v.startTime, endTime: v.endTime }
    return editing && editing !== 'new'
      ? { method: 'PUT', path: admin(`/class-schedules/${editing.id}`), body: { ...body, version: editing.version } }
      : { method: 'POST', path: admin('/class-schedules'), body }
  })
  const remove = useWrite((id: number) => ({ method: 'DELETE', path: admin(`/class-schedules/${id}`) }))

  const choose = (k: string, v: string) => {
    const next = new URLSearchParams(params)
    if (v) next.set(k, v); else next.delete(k)
    setParams(next, { replace: true })
  }
  const teachers = new Map((schedules.data ?? []).flatMap((c) => c.teachers).map((t) => [t.id, t.name]))
  const shown = (schedules.data ?? []).filter((c) => (!room || c.classroomId === room) && (!teacher || c.teachers.some((t) => t.id === teacher)))
  const days = DAYS.filter((d, i) => i < 5 || shown.some((c) => c.dayOfWeek === d))

  const initial: Values = editing && editing !== 'new' ? {
    courseSectionId: String(editing.courseSectionId), classroomId: String(editing.classroomId), dayOfWeek: editing.dayOfWeek,
    startTime: time(editing.startTime), endTime: time(editing.endTime),
  } : { classroomId: room ? String(room) : '' }

  return (
    <section>
      <div className="row-between">
        <h1>Timetable</h1>
        {editing === null && <button type="button" disabled={!semesterId} onClick={() => { save.reset(); setEditing('new') }}>Add class time</button>}
      </div>
      <div className="filters">
        <label>
          Semester
          <select value={semesterId ?? ''} onChange={(e) => choose('semester', e.target.value)}>
            {(semesters.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </label>
        <label>
          Room
          <select value={room ?? ''} onChange={(e) => choose('room', e.target.value)}>
            <option value="">All rooms</option>
            {(rooms.data ?? []).map((r) => <option key={r.id} value={r.id}>{r.building} {r.roomNumber}</option>)}
          </select>
        </label>
        <label>
          Teacher
          <select value={teacher ?? ''} onChange={(e) => choose('teacher', e.target.value)}>
            <option value="">All teachers</option>
            {[...teachers].sort((a, b) => a[1].localeCompare(b[1])).map(([id, name]) => <option key={id} value={id}>{name}</option>)}
          </select>
        </label>
      </div>
      {editing !== null && (
        <SimpleForm key={editing === 'new' ? 'new' : editing.id} title={editing === 'new' ? 'New class time' : 'Edit class time'}
                    initial={initial} submitLabel={editing === 'new' ? 'Add' : 'Save changes'} busy={save.isPending}
                    error={save.error}
                    onReload={editing === 'new' ? undefined
                      : () => setEditing(schedules.data?.find((c) => c.id === editing.id) ?? editing)}
                    fields={[
                      { name: 'courseSectionId', label: 'Section', type: 'custom', required: true,
                        render: (value, set) => (
                          <SearchPicker kind="section" label="Section" required semesterId={semesterId}
                                        placeholder="Type a course code, e.g. CS101"
                                        value={value ? Number(value) : null}
                                        selectedLabel={editing && editing !== 'new' && String(editing.courseSectionId) === value
                                          ? `${editing.courseCode} section ${editing.sectionCode}` : undefined}
                                        onChange={(o) => set(o ? String(o.id) : '')} />
                        ) },
                      { name: 'classroomId', label: 'Room', type: 'select', required: true,
                        options: (rooms.data ?? []).map((r) => ({ value: String(r.id), label: `${r.building} ${r.roomNumber}${r.capacity ? ` (${r.capacity} seats)` : ''}` })) },
                      { name: 'dayOfWeek', label: 'Day', type: 'select', required: true, options: DAYS.map((d) => ({ value: d, label: dayName(d) })) },
                      { name: 'startTime', label: 'Starts', type: 'time', required: true },
                      { name: 'endTime', label: 'Ends', type: 'time', required: true },
                    ]}
                    check={(v) => v.startTime && v.endTime && v.endTime <= v.startTime ? 'The class must end after it starts.' : null}
                    onSubmit={(v) => save.mutate(v, { onSuccess: () => setEditing(null) })}
                    onCancel={() => setEditing(null)} />
      )}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={schedules}>
        {() => shown.length === 0 ? <p className="muted">No classes here.</p> : (
          <div className="week">
            {days.map((d) => (
              <div key={d} className="week-day">
                <h3>{dayName(d)}</h3>
                {shown.filter((c) => c.dayOfWeek === d).sort((a, b) => minutes(a.startTime) - minutes(b.startTime)).map((c) => (
                  <article key={c.id} className="card slot" aria-label={`${c.courseCode} ${c.sectionCode} ${dayName(d)}`}>
                    <strong>{time(c.startTime)}–{time(c.endTime)}</strong>
                    <span>{c.courseCode} section {c.sectionCode}</span>
                    <span className="muted small">{c.building} {c.roomNumber}</span>
                    <span className="muted small">{c.teachers.map((t) => t.name).join(', ') || 'No teacher'}</span>
                    <span className="row">
                      <button type="button" className="link" onClick={() => { save.reset(); setEditing(c) }}>Edit</button>
                      <ConfirmButton label="Delete" danger question="Delete this class time?" confirmLabel="Delete"
                                     busy={remove.isPending} onConfirm={() => remove.mutate(c.id)} />
                    </span>
                  </article>
                ))}
              </div>
            ))}
          </div>
        )}
      </QueryState>
    </section>
  )
}
