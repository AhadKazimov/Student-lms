import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { admin, optNum, useEnrollments, useExamRetakes, useSchedules, useSection, useTeachers, useWaitlist, useWrite } from '../../api/adminApi'
import type { Section } from '../../api/adminTypes'
import { BackLink } from '../../components/BackLink'
import { ConfirmButton } from '../../components/ConfirmButton'
import { FormError } from '../../components/FormError'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { SimpleForm } from '../../components/SimpleForm'
import { date, dateTime, dayName, label, num, time } from '../../lib/format'
import { useIsAdmin } from '../../auth/useAuth'
import { EnrollForm } from './EnrollForm'
import { AllowRetake, ExamRetakes } from './ExamRetakes'
import { t, tn } from '../../i18n'

export function AdminSectionPage() {
  const id = Number(useParams().sectionId)
  const section = useSection(Number.isInteger(id) ? id : null)
  return (
    <section>
      <BackLink to="/admin/sections">{t('menu.sections')}</BackLink>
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
  const save = useWrite(({ v, anyway }: { v: Record<string, string>; anyway?: boolean }) => ({ method: 'PUT', path: admin(`/course-sections/${s.id}`), body: {
    sectionCode: v.sectionCode.trim(), capacity: optNum(v.capacity), status: v.status, version: editing, allowStudentClashes: anyway,
  } }))
  const remove = useWrite(() => ({ method: 'DELETE', path: admin(`/course-sections/${s.id}`) }))
  const isAdmin = useIsAdmin()

  return (
    <>
      <div className="row-between">
        <h1>{s.courseCode} {t('common.sectionCode', { code: s.sectionCode })}</h1>
        <div className="row">
          {isAdmin && <Link to={`/admin/audit?sectionId=${s.id}`}>{t('asp.history')}</Link>}
          {editing === null && <button type="button" className="link" onClick={() => { save.reset(); setEditing(s.version) }}>{t('common.edit')}</button>}
          <ConfirmButton label={t('asp.delete')} danger question={t('asp.deleteQ')} confirmLabel={t('common.delete')} busy={remove.isPending}
                         onConfirm={() => remove.mutate(undefined, { onSuccess: () => navigate('/admin/sections') })} />
        </div>
      </div>
      <p className="muted">
        {s.courseName} · {s.semester} · {s.capacity != null ? t('tsec.studentsOf', { n: s.enrolled, capacity: s.capacity }) : tn('common.students', s.enrolled)} · {label(s.status)}
      </p>
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <FinalGrades s={s} />
      {editing !== null && (
        <SimpleForm title={t('asp.edit')} submitLabel={t('common.saveChanges')} busy={save.isPending}
                    error={save.error} onReload={() => setEditing(s.version)}
                    initial={{ sectionCode: s.sectionCode, capacity: s.capacity == null ? '' : String(s.capacity), status: s.status ?? 'ACTIVE' }}
                    fields={[
                      { name: 'sectionCode', label: t('asec.code'), required: true, maxLength: 10 },
                      { name: 'capacity', label: t('asec.capacity'), type: 'number', min: 1, placeholder: t('asec.noLimit') },
                      { name: 'status', label: t('col.status'), type: 'select', required: true, options: [
                        { value: 'ACTIVE', label: t('asp.active') },
                        { value: 'CLOSED', label: t('asp.closed') },
                        { value: 'CANCELLED', label: label('CANCELLED') },
                      ] },
                    ]}
                    check={(v) => v.capacity !== '' && Number(v.capacity) < s.enrolled ? t('asp.capacityBelow', { n: s.enrolled }) : null}
                    onSubmit={(v, anyway) => save.mutate({ v, anyway }, { onSuccess: () => setEditing(null) })}
                    onCancel={() => setEditing(null)} />
      )}
      <div className="grid-2">
        <Teachers s={s} />
        <ClassTimes sectionId={s.id} />
      </div>
      <ExamRetakes sectionId={s.id} />
      <Enrollments sectionId={s.id} open={s.status === 'ACTIVE' && s.gradesSubmittedAt == null} submitted={s.gradesSubmittedAt != null} />
      <Waitlist sectionId={s.id} />
    </>
  )
}

/** Whether the final grades are submitted, and reopening them (with a reason, which goes into the audit log). */
function FinalGrades({ s }: { s: Section }) {
  const [reopening, setReopening] = useState(false)
  const [reason, setReason] = useState('')
  const reopen = useWrite((why: string) => ({ method: 'POST', path: admin(`/course-sections/${s.id}/reopen-grades`), body: { reason: why } }))
  const isAdmin = useIsAdmin()

  if (!s.gradesSubmittedAt) return <p className="small">{t('asp.finalGrades')} <strong>{t('asp.notSubmitted')}</strong>.</p>
  return (
    <div className="notice" role="note">
      <div className="row-between">
        <span>{t('asp.submittedOn', { when: dateTime(s.gradesSubmittedAt) })}</span>
        {isAdmin && !reopening && <button type="button" className="link" onClick={() => setReopening(true)}>{t('asp.reopenGrades')}</button>}
      </div>
      {reopening && (
        <form className="stack" onSubmit={(e) => {
          e.preventDefault()
          reopen.mutate(reason.trim(), { onSuccess: () => { setReopening(false); setReason('') } })
        }}>
          <label>{t('asp.why')}
            <textarea rows={2} maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
          </label>
          <p className="muted small">{t('asp.reopenNote')}</p>
          <div className="row">
            <button type="submit" disabled={!reason.trim() || reopen.isPending}>{t('asp.reopen')}</button>
            <button type="button" className="link" onClick={() => setReopening(false)}>{t('common.cancel')}</button>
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
  const free = (teachers.data ?? []).filter((x) => !s.teachers.some((y) => y.id === x.teacherId))

  return (
    <div className="card">
      <h2>{t('tab.teachers')}</h2>
      {s.teachers.length === 0 ? <p className="notice small">{t('asp.noTeacher')}</p> : (
        <ul className="list">
          {s.teachers.map((x) => (
            <li key={x.id}>
              <Link to={`/admin/teachers/${x.id}`}>{x.name}</Link>{' '}
              <ConfirmButton label={t('asp.unassign')} about={x.name} danger question={t('asp.unassignQ', { name: x.name })} confirmLabel={t('asp.unassign')}
                             busy={unassign.isPending} onConfirm={() => unassign.mutate(x.id)} />
            </li>
          ))}
        </ul>
      )}
      <form className="row" onSubmit={(e) => { e.preventDefault(); assign.mutate(Number(pick), { onSuccess: () => setPick('') }) }}>
        <select aria-label={t('asp.teacherToAssign')} value={pick} onChange={(e) => { assign.reset(); setPick(e.target.value) }}>
          <option value="">{t('asp.chooseTeacher')}</option>
          {free.map((x) => <option key={x.teacherId} value={x.teacherId}>{x.firstName} {x.lastName}</option>)}
        </select>
        <button type="submit" disabled={!pick || assign.isPending}>{t('asp.assign')}</button>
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
      <h2>{t('asp.classTimes')}</h2>
      <QueryState query={schedules} empty={(d) => d.length === 0} emptyText={t('enroll.noTimes')}>
        {(list) => (
          <ul className="list">
            {list.map((c) => <li key={c.id}>{dayName(c.dayOfWeek)} {time(c.startTime)}–{time(c.endTime)}, {c.building} {c.roomNumber}</li>)}
          </ul>
        )}
      </QueryState>
      <p className="small"><Link to="/admin/timetable">{t('asp.changeInTimetable')}</Link></p>
    </div>
  )
}

function Enrollments({ sectionId, open, submitted }: { sectionId: number; open: boolean; submitted: boolean }) {
  const retakes = useExamRetakes(sectionId)
  // The enrollment whose retake form is open.
  const [allowing, setAllowing] = useState<number | null>(null)
  const [page, setPage] = useState(0)
  const list = useEnrollments(sectionId, page)
  const change = useWrite((v: { id: number; action: 'drop' | 'reinstate'; name: string; anyway?: boolean }) => ({ method: 'POST', path: admin(`/enrollments/${v.id}/${v.action}${v.anyway ? '?anyway=true' : ''}`) }))
  return (
    <>
      <h2>{t('asp.enrollments')}</h2>
      {open && <EnrollForm sectionId={sectionId} />}
      {change.isError && change.variables && (
        <div>
          <strong>{change.variables.name}</strong>
          <FormError error={change.error} anywayLabel={t('asp.reinstateAnyway')} onAnyway={() => change.mutate({ ...change.variables!, anyway: true })} />
        </div>
      )}
      <QueryState query={list} empty={(d) => d.total === 0} emptyText={t('asp.nobody')}>
        {({ items: rows, total, size }) => (
          <>
          {rows.filter((e) => e.id === allowing).map((e) => (
            <AllowRetake key={e.id} enrollmentId={e.id} name={e.studentName} onClose={() => setAllowing(null)} />
          ))}
          <table className="wide" aria-label={t('asp.enrollments')}>
            <thead><tr><th>{t('col.student')}</th><th>{t('login.email')}</th><th>{t('asp.enrolledOn')}</th><th>{t('col.status')}</th><th>{t('col.finalGrade')}</th><th><span className="sr-only">{t('col.actions')}</span></th></tr></thead>
            <tbody>
              {rows.map((e) => (
                <tr key={e.id} className={e.status === 'ACTIVE' ? undefined : 'dim'}>
                  <td><Link to={`/admin/students/${e.studentId}`}>{e.studentName}</Link></td>
                  <td>{e.email}</td>
                  <td>{date(e.enrollmentDate)}</td>
                  <td>{label(e.status)}</td>
                  <td>{e.finalGrade == null ? '–' : `${num(e.finalGrade)} ${e.letterGrade ?? ''}`}</td>
                  <td className="actions">
                    {submitted && e.status === 'ACTIVE' && e.letterGrade === 'F' && retakes.data && !retakes.data.some((r) => r.enrollmentId === e.id)
                      && allowing !== e.id && <button type="button" className="link" aria-label={`${t('retake.allow')}: ${e.studentName}`} onClick={() => setAllowing(e.id)}>{t('retake.allow')}</button>}
                    {e.status === 'ACTIVE' ? !submitted && (
                      <ConfirmButton label={t('asp.drop')} about={e.studentName} danger question={t('asp.dropQ', { name: e.studentName })} confirmLabel={t('asp.drop')} busy={change.isPending}
                                     onConfirm={() => change.mutate({ id: e.id, action: 'drop', name: e.studentName })} />
                    ) : e.status === 'DROPPED' && !submitted ? (
                      <ConfirmButton label={t('asp.reinstate')} about={e.studentName} question={t('asp.reinstateQ', { name: e.studentName })} confirmLabel={t('asp.reinstate')}
                                     busy={change.isPending} onConfirm={() => change.mutate({ id: e.id, action: 'reinstate', name: e.studentName })} />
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

/** Who waits for a seat, first in line first; an admin or registrar can take someone off. */
function Waitlist({ sectionId }: { sectionId: number }) {
  const list = useWaitlist(sectionId)
  const remove = useWrite((studentId: number) => ({ method: 'DELETE', path: admin(`/course-sections/${sectionId}/waitlist/${studentId}`) }))
  return (
    <>
      <h2>{t('asp.waitlist')}</h2>
      <p className="muted small">{t('asp.waitlistNote')}</p>
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={list} empty={(d) => d.length === 0} emptyText={t('asp.waitlistEmpty')}>
        {(rows) => (
          <table aria-label={t('asp.waitlist')}>
            <thead><tr><th>#</th><th>{t('col.student')}</th><th>{t('login.email')}</th><th>{t('asp.joined')}</th><th><span className="sr-only">{t('col.actions')}</span></th></tr></thead>
            <tbody>
              {rows.map((w) => (
                <tr key={w.studentId}>
                  <td>{w.position}</td>
                  <td><Link to={`/admin/students/${w.studentId}`}>{w.name}</Link></td>
                  <td>{w.email}</td>
                  <td>{dateTime(w.joinedAt)}</td>
                  <td className="actions">
                    <ConfirmButton label={t('asp.removeWaiting')} about={w.name} danger question={t('asp.removeWaitingQ', { name: w.name })}
                                   confirmLabel={t('asp.removeWaiting')} busy={remove.isPending} onConfirm={() => remove.mutate(w.studentId)} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </QueryState>
    </>
  )
}
