import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { admin, optNum, useEnrollments, useSchedules, useSection, useTeachers, useWrite } from '../../api/adminApi'
import type { Section } from '../../api/adminTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { SimpleForm } from '../../components/SimpleForm'
import { date, dateTime, dayName, label, num, time } from '../../lib/format'
import { useIsAdmin } from '../../auth/useAuth'

export function AdminSectionPage() {
  const id = Number(useParams().sectionId)
  const section = useSection(Number.isInteger(id) ? id : null)
  return (
    <section>
      <p><Link to="/admin/sections">← Sections</Link></p>
      <QueryState query={section}>
        {(s) => <SectionDetail s={s} />}
      </QueryState>
    </section>
  )
}

function SectionDetail({ s }: { s: Section }) {
  const navigate = useNavigate()
  // The version the edit started from: fixed when the form opens (the page itself refreshes), changed only by Reload.
  const [editing, setEditing] = useState<number | null>(null)
  const save = useWrite((v: Record<string, string>) => ({ method: 'PUT', path: admin(`/course-sections/${s.id}`), body: {
    sectionCode: v.sectionCode.trim(), capacity: optNum(v.capacity), status: v.status, version: editing,
  } }))
  const remove = useWrite(() => ({ method: 'DELETE', path: admin(`/course-sections/${s.id}`) }))
  const isAdmin = useIsAdmin()

  return (
    <>
      <div className="row-between">
        <h1>{s.courseCode} section {s.sectionCode}</h1>
        <div className="row">
          {isAdmin && <Link to={`/admin/audit?sectionId=${s.id}`}>History</Link>}
          {editing === null && <button type="button" className="link" onClick={() => { save.reset(); setEditing(s.version) }}>Edit</button>}
          <ConfirmButton label="Delete section" danger question="Delete this section?" confirmLabel="Delete" busy={remove.isPending}
                         onConfirm={() => remove.mutate(undefined, { onSuccess: () => navigate('/admin/sections') })} />
        </div>
      </div>
      <p className="muted">
        {s.courseName} · {s.semester} · {s.enrolled}{s.capacity != null ? ` of ${s.capacity}` : ''} students · {label(s.status)}
      </p>
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <FinalGrades s={s} />
      {editing !== null && (
        <SimpleForm title="Edit section" submitLabel="Save changes" busy={save.isPending}
                    error={save.error} onReload={() => setEditing(s.version)}
                    initial={{ sectionCode: s.sectionCode, capacity: s.capacity == null ? '' : String(s.capacity), status: s.status ?? 'ACTIVE' }}
                    fields={[
                      { name: 'sectionCode', label: 'Section code', required: true, maxLength: 10 },
                      { name: 'capacity', label: 'Capacity', type: 'number', min: 1, placeholder: 'No limit' },
                      { name: 'status', label: 'Status', type: 'select', required: true, options: [
                        { value: 'ACTIVE', label: 'Active (open for enrollment)' },
                        { value: 'CLOSED', label: 'Closed (no new enrollments)' },
                        { value: 'CANCELLED', label: 'Cancelled' },
                      ] },
                    ]}
                    check={(v) => v.capacity !== '' && Number(v.capacity) < s.enrolled ? `Capacity cannot go below the ${s.enrolled} enrolled.` : null}
                    onSubmit={(v) => save.mutate(v, { onSuccess: () => setEditing(null) })}
                    onCancel={() => setEditing(null)} />
      )}
      <div className="grid-2">
        <Teachers s={s} />
        <ClassTimes sectionId={s.id} />
      </div>
      <Enrollments sectionId={s.id} />
    </>
  )
}

/** Whether the final grades are submitted, and reopening them (with a reason, which goes into the audit log). */
function FinalGrades({ s }: { s: Section }) {
  const [reopening, setReopening] = useState(false)
  const [reason, setReason] = useState('')
  const reopen = useWrite((why: string) => ({ method: 'POST', path: admin(`/course-sections/${s.id}/reopen-grades`), body: { reason: why } }))
  const isAdmin = useIsAdmin()

  if (!s.gradesSubmittedAt) return <p className="small">Final grades: <strong>not submitted yet</strong>.</p>
  return (
    <div className="notice" role="note">
      <div className="row-between">
        <span>Final grades submitted on {dateTime(s.gradesSubmittedAt)}. The section is locked.</span>
        {isAdmin && !reopening && <button type="button" className="link" onClick={() => setReopening(true)}>Reopen grades…</button>}
      </div>
      {reopening && (
        <form className="stack" onSubmit={(e) => {
          e.preventDefault()
          reopen.mutate(reason.trim(), { onSuccess: () => { setReopening(false); setReason('') } })
        }}>
          <label>Why are the grades being reopened?
            <textarea rows={2} maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
          </label>
          <p className="muted small">The teacher can then change grades and must submit them again. Students' GPAs stop counting this section until then.</p>
          <div className="row">
            <button type="submit" disabled={!reason.trim() || reopen.isPending}>Reopen</button>
            <button type="button" className="link" onClick={() => setReopening(false)}>Cancel</button>
          </div>
          {reopen.isError && <p className="error" role="alert">{reopen.error.message}</p>}
        </form>
      )}
    </div>
  )
}

function Teachers({ s }: { s: Section }) {
  const teachers = useTeachers()
  const [pick, setPick] = useState('')
  const assign = useWrite((teacherId: number) => ({ method: 'POST', path: admin('/assign-teacher'), body: { teacherId, courseSectionId: s.id } }))
  const unassign = useWrite((teacherId: number) => ({ method: 'DELETE', path: admin(`/course-sections/${s.id}/teachers/${teacherId}`) }))
  const free = (teachers.data ?? []).filter((t) => !s.teachers.some((x) => x.id === t.teacherId))

  return (
    <div className="card">
      <h2>Teachers</h2>
      {s.teachers.length === 0 ? <p className="notice small">No teacher yet.</p> : (
        <ul className="list">
          {s.teachers.map((t) => (
            <li key={t.id}>
              <Link to={`/admin/teachers/${t.id}`}>{t.name}</Link>{' '}
              <ConfirmButton label="Unassign" danger question={`Take ${t.name} off this section?`} confirmLabel="Unassign"
                             busy={unassign.isPending} onConfirm={() => unassign.mutate(t.id)} />
            </li>
          ))}
        </ul>
      )}
      <form className="row" onSubmit={(e) => { e.preventDefault(); assign.mutate(Number(pick), { onSuccess: () => setPick('') }) }}>
        <select aria-label="Teacher to assign" value={pick} onChange={(e) => { assign.reset(); setPick(e.target.value) }}>
          <option value="">Choose a teacher…</option>
          {free.map((t) => <option key={t.teacherId} value={t.teacherId}>{t.firstName} {t.lastName}</option>)}
        </select>
        <button type="submit" disabled={!pick || assign.isPending}>Assign</button>
      </form>
      {assign.isError && <p className="error" role="alert">{assign.error.message}</p>}
      {unassign.isError && <p className="error" role="alert">{unassign.error.message}</p>}
    </div>
  )
}

function ClassTimes({ sectionId }: { sectionId: number }) {
  const schedules = useSchedules(null, sectionId)
  return (
    <div className="card">
      <h2>Class times</h2>
      <QueryState query={schedules} empty={(d) => d.length === 0} emptyText="No class times yet.">
        {(list) => (
          <ul className="list">
            {list.map((c) => <li key={c.id}>{dayName(c.dayOfWeek)} {time(c.startTime)}–{time(c.endTime)}, {c.building} {c.roomNumber}</li>)}
          </ul>
        )}
      </QueryState>
      <p className="small"><Link to="/admin/timetable">Change them in the timetable</Link></p>
    </div>
  )
}

function Enrollments({ sectionId }: { sectionId: number }) {
  const [page, setPage] = useState(0)
  const list = useEnrollments(sectionId, page)
  const change = useWrite((v: { id: number; action: 'drop' | 'reinstate' }) => ({ method: 'POST', path: admin(`/enrollments/${v.id}/${v.action}`) }))
  return (
    <>
      <h2>Enrollments</h2>
      {change.isError && <p className="error" role="alert">{change.error.message}</p>}
      <QueryState query={list} empty={(d) => d.total === 0} emptyText="Nobody has enrolled yet.">
        {({ items: rows, total, size }) => (
          <>
          <table>
            <thead><tr><th>Student</th><th>Email</th><th>Enrolled</th><th>Status</th><th>Final grade</th><th /></tr></thead>
            <tbody>
              {rows.map((e) => (
                <tr key={e.id} className={e.status === 'ACTIVE' ? undefined : 'dim'}>
                  <td><Link to={`/admin/students/${e.studentId}`}>{e.studentName}</Link></td>
                  <td>{e.email}</td>
                  <td>{date(e.enrollmentDate)}</td>
                  <td>{label(e.status)}</td>
                  <td>{e.finalGrade == null ? '–' : `${num(e.finalGrade)} ${e.letterGrade ?? ''}`}</td>
                  <td className="actions">
                    {e.status === 'ACTIVE' ? (
                      <ConfirmButton label="Drop" danger question={`Drop ${e.studentName}?`} confirmLabel="Drop" busy={change.isPending}
                                     onConfirm={() => change.mutate({ id: e.id, action: 'drop' })} />
                    ) : e.status === 'DROPPED' ? (
                      <ConfirmButton label="Reinstate" question={`Put ${e.studentName} back in the section?`} confirmLabel="Reinstate"
                                     busy={change.isPending} onConfirm={() => change.mutate({ id: e.id, action: 'reinstate' })} />
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pager page={page} size={size} total={total} shown={rows.length} onPage={setPage} />
          </>
        )}
      </QueryState>
    </>
  )
}
