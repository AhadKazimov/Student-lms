import { useSearchParams } from 'react-router'
import { AUDIT_PAGE_SIZE, useAudit, useSections, useUsers } from '../../api/adminApi'
import type { AuditEntry, AuditFilter } from '../../api/adminTypes'
import { QueryState } from '../../components/QueryState'
import { dateTime, label } from '../../lib/format'

/** The actions the app records, for the filter. */
const ACTIONS = [
  'GRADE_GIVEN', 'GRADE_CHANGED', 'FINAL_GRADE_SET', 'GRADES_SUBMITTED', 'GRADES_REOPENED', 'ATTENDANCE_MARKED', 'ATTENDANCE_CHANGED',
  'ASSESSMENT_CREATED', 'ASSESSMENT_CHANGED', 'ASSESSMENT_DELETED', 'ENROLLMENT_DROPPED', 'ENROLLMENT_REINSTATED',
  'ACCOUNT_CREATED', 'ACCOUNT_ACTIVATED', 'ACCOUNT_DEACTIVATED', 'PASSWORD_CHANGED', 'PASSWORD_RESET',
  'TEACHER_ASSIGNED', 'TEACHER_UNASSIGNED', 'SECTION_CHANGED', 'SECTION_DELETED', 'COURSE_DELETED',
  'BUILDING_DELETED', 'ROOM_DELETED', 'CLASS_TIME_DELETED', 'SEMESTER_DELETED', 'EXAM_APPROVED', 'EXAM_REJECTED',
]

const num = (v: string | null) => (v && /^\d+$/.test(v) ? Number(v) : null)

/** Who changed what and when. The filters live in the address, so a section's History link opens it filtered. */
export function AuditPage() {
  const [params, setParams] = useSearchParams()
  const filter: AuditFilter = {
    sectionId: num(params.get('sectionId')),
    userId: num(params.get('userId')),
    action: params.get('action') ?? '',
    from: params.get('from') ?? '',
    to: params.get('to') ?? '',
    page: num(params.get('page')) ?? 0,
  }
  const set = (key: keyof AuditFilter, value: string) => {
    const next = new URLSearchParams(params)
    if (value) next.set(key, value)
    else next.delete(key)
    if (key !== 'page') next.delete('page')
    setParams(next)
  }

  const audit = useAudit(filter)
  const sections = useSections()
  const users = useUsers('', '')

  return (
    <section>
      <h1>Audit log</h1>
      <p className="muted">Every change to grades, attendance, assessments, enrollments, accounts and admin records. Entries cannot be edited or deleted.</p>
      <div className="filters">
        <label>Section
          <select value={filter.sectionId ?? ''} onChange={(e) => set('sectionId', e.target.value)}>
            <option value="">All sections</option>
            {(sections.data ?? []).map((s) => (
              <option key={s.id} value={s.id}>{s.courseCode}-{s.sectionCode} ({s.semester})</option>
            ))}
          </select>
        </label>
        <label>Person
          <select value={filter.userId ?? ''} onChange={(e) => set('userId', e.target.value)}>
            <option value="">Anyone</option>
            {(users.data ?? []).map((u) => (
              <option key={u.id} value={u.id}>{u.firstName} {u.lastName} ({label(u.role)})</option>
            ))}
          </select>
        </label>
        <label>Action
          <select value={filter.action} onChange={(e) => set('action', e.target.value)}>
            <option value="">Any action</option>
            {ACTIONS.map((a) => <option key={a} value={a}>{label(a)}</option>)}
          </select>
        </label>
        <label className="date">From <input type="date" value={filter.from} onChange={(e) => set('from', e.target.value)} /></label>
        <label className="date">To <input type="date" value={filter.to} onChange={(e) => set('to', e.target.value)} /></label>
      </div>
      <QueryState query={audit}>
        {(page) => {
          const last = Math.max(0, Math.ceil(page.total / AUDIT_PAGE_SIZE) - 1)
          return page.items.length === 0 ? <p className="muted">No changes recorded{page.total > 0 ? ' on this page' : ''}.</p> : (
            <>
              <table>
                <thead><tr><th>When</th><th>Who</th><th>What</th><th>Section</th><th>Change</th></tr></thead>
                <tbody>{page.items.map((e) => <Row key={e.id} e={e} />)}</tbody>
              </table>
              <div className="row-between">
                <span className="muted small">
                  {page.page * AUDIT_PAGE_SIZE + 1}–{page.page * AUDIT_PAGE_SIZE + page.items.length} of {page.total}
                </span>
                <div className="row">
                  <button type="button" className="link" disabled={page.page === 0} onClick={() => set('page', String(page.page - 1))}>← Newer</button>
                  <button type="button" className="link" disabled={page.page >= last} onClick={() => set('page', String(page.page + 1))}>Older →</button>
                </div>
              </div>
            </>
          )
        }}
      </QueryState>
    </section>
  )
}

function Row({ e }: { e: AuditEntry }) {
  return (
    <tr>
      <td className="nowrap">{dateTime(e.at)}</td>
      <td>{e.actorEmail ?? <span className="muted">system</span>}{e.actorRole && <span className="muted small"> · {label(e.actorRole)}</span>}</td>
      <td>
        {label(e.action)}
        {e.subjectName && <div className="small">{e.subjectName}</div>}
      </td>
      <td>{e.section ?? (e.sectionId != null ? `Section ${e.sectionId}` : '–')}</td>
      <td>
        <Change details={e.details} />
        {e.reason && <div className="small">Reason: {e.reason}</div>}
      </td>
    </tr>
  )
}

/** "score: 8 → 9" for each value that changed, then any other facts. */
function Change({ details }: { details: Record<string, unknown> | null }) {
  if (!details) return null
  const before = (details.before ?? {}) as Record<string, unknown>
  const after = (details.after ?? {}) as Record<string, unknown>
  const keys = [...new Set([...Object.keys(before), ...Object.keys(after)])]
    .filter((k) => !('before' in details && 'after' in details) || show(before[k]) !== show(after[k]))
  const extra = Object.entries(details).filter(([k]) => k !== 'before' && k !== 'after')
  return (
    <ul className="changes small">
      {keys.map((k) => (
        <li key={k}>
          {label(k)}: {'before' in details && <>{show(before[k])}{'after' in details && ' → '}</>}{'after' in details && show(after[k])}
        </li>
      ))}
      {extra.map(([k, v]) => <li key={k} className="muted">{label(k)}: {show(v)}</li>)}
    </ul>
  )
}

function show(v: unknown): string {
  if (v === null || v === undefined || v === '') return '–'
  return typeof v === 'object' ? JSON.stringify(v) : String(v)
}
