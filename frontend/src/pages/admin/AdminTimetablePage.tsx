import { useEffect, useRef, useState } from 'react'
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
import { named } from '../../lib/named'
import { t } from '../../i18n'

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
  // The form opens above the week, often out of sight of the class it is for: the focus takes the screen there.
  const place = useRef<HTMLDivElement>(null)
  const open = editing === null || editing === 'new' ? editing : editing.id
  useEffect(() => { if (open !== null) place.current?.querySelector<HTMLElement>('input, select')?.focus() }, [open])

  const save = useWrite(({ v, anyway }: { v: Values; anyway?: boolean }) => {
    const body = { courseSectionId: Number(v.courseSectionId), classroomId: Number(v.classroomId), dayOfWeek: v.dayOfWeek,
                   startTime: v.startTime, endTime: v.endTime, allowStudentClashes: anyway }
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
  const teachers = new Map((schedules.data ?? []).flatMap((c) => c.teachers).map((x) => [x.id, x.name]))
  const shown = (schedules.data ?? []).filter((c) => (!room || c.classroomId === room) && (!teacher || c.teachers.some((x) => x.id === teacher)))
  const days = DAYS.filter((d, i) => i < 5 || shown.some((c) => c.dayOfWeek === d))

  const initial: Values = editing && editing !== 'new' ? {
    courseSectionId: String(editing.courseSectionId), classroomId: String(editing.classroomId), dayOfWeek: editing.dayOfWeek,
    startTime: time(editing.startTime), endTime: time(editing.endTime),
  } : { classroomId: room ? String(room) : '' }

  return (
    <section>
      <div className="row-between">
        <h1>{t('menu.timetable')}</h1>
        {editing === null && <button type="button" disabled={!semesterId} onClick={() => { save.reset(); setEditing('new') }}>{t('atime.add')}</button>}
      </div>
      <div className="filters">
        <label>
          {t('field.semester')}
          <select value={semesterId ?? ''} onChange={(e) => choose('semester', e.target.value)}>
            {(semesters.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </label>
        <label>
          {t('rooms.room')}
          <select value={room ?? ''} onChange={(e) => choose('room', e.target.value)}>
            <option value="">{t('atime.allRooms')}</option>
            {(rooms.data ?? []).map((r) => <option key={r.id} value={r.id}>{r.building} {r.roomNumber}</option>)}
          </select>
        </label>
        <label>
          {t('atime.teacher')}
          <select value={teacher ?? ''} onChange={(e) => choose('teacher', e.target.value)}>
            <option value="">{t('atime.allTeachers')}</option>
            {[...teachers].sort((a, b) => a[1].localeCompare(b[1])).map(([id, name]) => <option key={id} value={id}>{name}</option>)}
          </select>
        </label>
      </div>
      <div ref={place}>{editing !== null && (
        <SimpleForm key={editing === 'new' ? 'new' : editing.id} title={editing === 'new' ? t('atime.new') : t('atime.edit')}
                    initial={initial} submitLabel={editing === 'new' ? t('common.add') : t('common.saveChanges')} busy={save.isPending}
                    error={save.error}
                    onReload={editing === 'new' ? undefined
                      : () => setEditing(schedules.data?.find((c) => c.id === editing.id) ?? editing)}
                    fields={[
                      { name: 'courseSectionId', label: t('col.section'), type: 'custom', required: true,
                        render: (value, set) => (
                          <SearchPicker kind="section" label={t('col.section')} required semesterId={semesterId}
                                        placeholder={t('atime.sectionPlaceholder')}
                                        value={value ? Number(value) : null}
                                        selectedLabel={editing && editing !== 'new' && String(editing.courseSectionId) === value
                                          ? `${editing.courseCode} ${t('common.sectionCode', { code: editing.sectionCode })}` : undefined}
                                        onChange={(o) => set(o ? String(o.id) : '')} />
                        ) },
                      { name: 'classroomId', label: t('rooms.room'), type: 'select', required: true,
                        options: (rooms.data ?? []).map((r) => ({ value: String(r.id), label: `${r.building} ${r.roomNumber}${r.capacity ? ` (${t('atime.seats', { n: r.capacity })})` : ''}` })) },
                      { name: 'dayOfWeek', label: t('atime.day'), type: 'select', required: true, options: DAYS.map((d) => ({ value: d, label: dayName(d) })) },
                      { name: 'startTime', label: t('sem.starts'), type: 'time', required: true },
                      { name: 'endTime', label: t('sem.ends'), type: 'time', required: true },
                    ]}
                    check={(v) => v.startTime && v.endTime && v.endTime <= v.startTime ? t('atime.endAfterStart') : null}
                    onSubmit={(v, anyway) => save.mutate({ v, anyway }, { onSuccess: () => setEditing(null) })}
                    onCancel={() => setEditing(null)} />
      )}</div>
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={schedules}>
        {() => shown.length === 0 ? <p className="muted">{t('atime.none')}</p> : (
          <div className="week">
            {days.map((d) => (
              <div key={d} className="week-day">
                <h2 className="sub">{dayName(d)}</h2>
                {shown.filter((c) => c.dayOfWeek === d).sort((a, b) => minutes(a.startTime) - minutes(b.startTime)).map((c) => (
                  <article key={c.id} className="card slot" aria-label={`${c.courseCode} ${c.sectionCode} ${dayName(d)}`}>
                    <strong>{time(c.startTime)}–{time(c.endTime)}</strong>
                    <span>{c.courseCode} {t('common.sectionCode', { code: c.sectionCode })}</span>
                    <span className="muted small">{c.building} {c.roomNumber}</span>
                    <span className="muted small">{c.teachers.map((x) => x.name).join(', ') || t('atime.noTeacher')}</span>
                    <span className="row">
                      <button type="button" className="link" onClick={() => { save.reset(); setEditing(c) }} aria-label={named(t('common.edit'), `${c.courseCode} ${c.sectionCode} ${dayName(d)}`)}>{t('common.edit')}</button>
                      <ConfirmButton label={t('common.delete')} about={`${c.courseCode} ${c.sectionCode} ${dayName(d)}`} danger question={t('atime.deleteQ')} confirmLabel={t('common.delete')}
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
