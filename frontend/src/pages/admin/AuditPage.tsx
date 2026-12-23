import { useSearchParams } from 'react-router'
import { useAudit, useSection, useUser } from '../../api/adminApi'
import type { AuditEntry, AuditFilter } from '../../api/adminTypes'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { SearchPicker } from '../../components/SearchPicker'
import { dateTime, label } from '../../lib/format'
import { usePage, withoutPage } from '../../lib/usePage'
import { t } from '../../i18n'

/** The actions the app records, for the filter. */
const ACTIONS = [
  'GRADE_GIVEN', 'GRADE_CHANGED', 'FINAL_GRADE_SET', 'GRADES_SUBMITTED', 'GRADES_REOPENED', 'ATTENDANCE_MARKED', 'ATTENDANCE_CHANGED',
  'ASSESSMENT_CREATED', 'ASSESSMENT_CHANGED', 'ASSESSMENT_DELETED', 'ENROLLED_BY_STAFF', 'ENROLLED_FROM_WAITLIST', 'WAITLIST_REMOVED',
  'ENROLLMENT_DROPPED', 'ENROLLMENT_REINSTATED',
  'ACCOUNT_CREATED', 'ACCOUNT_ACTIVATED', 'ACCOUNT_DEACTIVATED', 'ROLE_CHANGED', 'PASSWORD_CHANGED', 'RESET_CODE_ISSUED', 'RESET_CODE_USED',
  // Only in entries from before one-time codes replaced password resets.
  'PASSWORD_RESET',
  'TEACHER_ASSIGNED', 'TEACHER_UNASSIGNED', 'SECTION_CHANGED', 'SECTION_DELETED', 'COURSE_DELETED',
  'BUILDING_DELETED', 'ROOM_DELETED', 'CLASS_TIME_DELETED', 'SEMESTER_DELETED', 'EXAM_APPROVED', 'EXAM_REJECTED',
  'IMPORT', 'SSO_LOGIN_LINKED', 'MESSAGE_REMOVED', 'MESSAGE_REPORT_DISMISSED', 'BLOCKED_WORD_ADDED', 'BLOCKED_WORD_REMOVED',
]

const num = (v: string | null) => (v && /^\d+$/.test(v) ? Number(v) : null)

/** Who changed what and when. The filters live in the address, so a section's History link opens it filtered. */
export function AuditPage() {
  const [params, setParams] = useSearchParams()
  const [page, setPage] = usePage()
  const filter: AuditFilter = {
    sectionId: num(params.get('sectionId')),
    userId: num(params.get('userId')),
    action: params.get('action') ?? '',
    from: params.get('from') ?? '',
    to: params.get('to') ?? '',
    page,
  }
  const set = (key: keyof AuditFilter, value: string) => {
    const next = withoutPage(params)
    if (value) next.set(key, value)
    else next.delete(key)
    setParams(next)
  }

  const audit = useAudit(filter)
  // Labels for filters that came in through the address (e.g. a section's History link).
  const section = useSection(filter.sectionId)
  const person = useUser(filter.userId)

  return (
    <section>
      <h1>{t('menu.audit')}</h1>
      <p className="muted">{t('audit.intro')}</p>
      <div className="filters">
        <SearchPicker kind="section" label={t('col.section')} placeholder={t('audit.sectionPlaceholder')} value={filter.sectionId}
                      selectedLabel={section.data && `${section.data.courseCode} ${t('common.sectionCode', { code: section.data.sectionCode })} (${section.data.semester})`}
                      onChange={(o) => set('sectionId', o ? String(o.id) : '')} />
        <SearchPicker kind="user" label={t('audit.person')} placeholder={t('audit.personPlaceholder')} value={filter.userId}
                      selectedLabel={person.data && `${person.data.firstName} ${person.data.lastName} (${label(person.data.role)})`}
                      onChange={(o) => set('userId', o ? String(o.id) : '')} />
        <label>{t('audit.action')}
          <select value={filter.action} onChange={(e) => set('action', e.target.value)}>
            <option value="">{t('audit.anyAction')}</option>
            {ACTIONS.map((a) => <option key={a} value={a}>{label(a)}</option>)}
          </select>
        </label>
        <label className="date">{t('audit.from')} <input type="date" value={filter.from} onChange={(e) => set('from', e.target.value)} /></label>
        <label className="date">{t('audit.to')} <input type="date" value={filter.to} onChange={(e) => set('to', e.target.value)} /></label>
      </div>
      <QueryState query={audit}>
        {(result) => result.items.length === 0 ? <p className="muted">{result.total > 0 ? t('audit.noneOnPage') : t('audit.none')}</p> : (
          <>
            <table>
              <thead><tr><th>{t('audit.when')}</th><th>{t('audit.who')}</th><th>{t('audit.what')}</th><th>{t('col.section')}</th><th>{t('audit.change')}</th></tr></thead>
              <tbody>{result.items.map((e) => <Row key={e.id} e={e} />)}</tbody>
            </table>
            <Pager page={result.page} size={result.size} total={result.total} shown={result.items.length}
                   onPage={setPage} labels={[t('audit.newer'), t('audit.older')]} />
          </>
        )}
      </QueryState>
    </section>
  )
}

function Row({ e }: { e: AuditEntry }) {
  return (
    <tr>
      <td className="nowrap">{dateTime(e.at)}</td>
      <td>{e.actorEmail ?? <span className="muted">{t('audit.system')}</span>}{e.actorRole && <span className="muted small"> · {label(e.actorRole)}</span>}</td>
      <td>
        {label(e.action)}
        {e.subjectName && <div className="small">{e.subjectName}</div>}
      </td>
      <td>{e.section ?? (e.sectionId != null ? t('common.sectionCap', { code: e.sectionId }) : '–')}</td>
      <td>
        <Change details={e.details} />
        {e.reason && <div className="small">{t('audit.reason', { text: e.reason })}</div>}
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
