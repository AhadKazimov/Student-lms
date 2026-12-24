import { useState, type ReactNode } from 'react'
import { Link, useSearchParams } from 'react-router'
import { admin, opt, optNum, useDepartments, useSpecializations, useUsers, useWrite } from '../../api/adminApi'
import type { AdminUser } from '../../api/adminTypes'
import { useEmailCounts } from '../../api/emailApi'
import { useAuth, useIsAdmin } from '../../auth/useAuth'
import { useBackState } from '../../lib/useBackState'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SimpleForm, type Field, type Values } from '../../components/SimpleForm'
import { Pager } from '../../components/Pager'
import { dateTime, label } from '../../lib/format'
import { usePage } from '../../lib/usePage'
import { useSearch, useSetFilter } from '../../lib/useSearch'
import { named } from '../../lib/named'
import { t, tAny } from '../../i18n'

/** The server accepts admission years from 1950 to next year. */
const LATEST_ADMISSION_YEAR = new Date().getFullYear() + 1

/** The one-time login code in a reply: shown once, never stored in readable form. */
interface WithCode { oneTimeCode?: string; code?: string; codeExpiresAt?: string; expiresAt?: string; emailed?: boolean; codeEmailed?: boolean }

/** "Their one-time login code is ABCD-EFGH-JKMN …": the only time the code is shown. */
function CodeNotice({ who, reply }: { who: string; reply: WithCode }) {
  const code = reply.oneTimeCode ?? reply.code
  const until = reply.codeExpiresAt ?? reply.expiresAt
  return (
    <span>
      {t('users.codeFor', { name: who })} <strong className="code">{code}</strong>
      {until && <> {t('users.codeUntil', { when: dateTime(until) })}</>}. {t('users.codeGive')}
      {(reply.emailed || reply.codeEmailed) && <> {t('users.codeEmailed')}</>}
    </span>
  )
}

export function UsersPage() {
  const [params] = useSearchParams()
  const role = params.get('role') ?? ''
  const setFilter = useSetFilter()
  const { search, setSearch, q } = useSearch()
  const [page, setPage] = usePage()
  const users = useUsers(role, q, page)
  const [creating, setCreating] = useState<'STUDENT' | 'TEACHER' | null>(null)
  const [done, setDone] = useState<ReactNode | null>(null)

  return (
    <section>
      <h1>{t('menu.users')}</h1>
      <div className="row-between">
        <div className="filters">
          <label>
            {t('users.role')}
            <select value={role} onChange={(e) => setFilter('role', e.target.value)}>
              <option value="">{t('users.everyone')}</option>
              <option value="STUDENT">{t('enum.STUDENTS')}</option>
              <option value="TEACHER">{t('enum.TEACHERS')}</option>
              <option value="REGISTRAR">{t('users.registrars')}</option>
              <option value="ADMIN">{t('users.admins')}</option>
            </select>
          </label>
          <label>
            {t('common.search')}
            <input type="search" placeholder={t('users.searchPlaceholder')} value={search} onChange={(e) => setSearch(e.target.value)} />
          </label>
        </div>
        {creating === null && (
          <div className="row">
            <button type="button" onClick={() => { setDone(null); setCreating('STUDENT') }}>{t('users.newStudent')}</button>
            <button type="button" onClick={() => { setDone(null); setCreating('TEACHER') }}>{t('users.newTeacher')}</button>
          </div>
        )}
      </div>
      {creating && (
        <CreateUser role={creating} onDone={(msg) => { setCreating(null); setDone(msg) }} onCancel={() => setCreating(null)} />
      )}
      {done && <p className="ok-text" role="status">{done}</p>}
      <QueryState query={users} empty={(d) => d.total === 0} emptyText={t('users.nobody')}>
        {({ items: list, total, size }) => (
          <>
          <table className="wide" aria-label={t('menu.users')}>
            <thead><tr><th>{t('field.name')}</th><th>{t('login.email')}</th><th>{t('users.role')}</th><th>{t('col.number')}</th><th>{t('account.title')}</th><th><span className="sr-only">{t('col.actions')}</span></th></tr></thead>
            <tbody>{list.map((u) => <UserRow key={u.id} u={u} />)}</tbody>
          </table>
          <Pager page={page} size={size} total={total} shown={list.length} onPage={setPage} />
          </>
        )}
      </QueryState>
    </section>
  )
}

function UserRow({ u }: { u: AdminUser }) {
  const { user: me } = useAuth()
  const isAdmin = useIsAdmin()
  const back = useBackState()
  // A registrar manages student and teacher accounts only; nobody manages their own here.
  const mayManage = u.id !== me?.id && (isAdmin || u.role === 'STUDENT' || u.role === 'TEACHER')
  const toggle = useWrite(() => ({ method: 'POST', path: admin(`/users/${u.id}/${u.active ? 'deactivate' : 'activate'}`) }))
  const issue = useWrite((email: boolean) => ({ method: 'POST', path: admin(`/users/${u.id}/reset-code${email ? '?email=true' : ''}`) }))
  const emailOn = useEmailCounts().data?.emailEnabled === true
  const [changingRole, setChangingRole] = useState(false)
  const [roleChanged, setRoleChanged] = useState<string | null>(null)
  const name = `${u.firstName} ${u.lastName}`
  // Someone who changed role keeps their old record too; link the one for the role they have now.
  const link = u.role === 'STUDENT' && u.studentId ? `/admin/students/${u.studentId}`
    : u.role === 'TEACHER' && u.teacherId ? `/admin/teachers/${u.teacherId}` : null

  return (
    <>
      <tr className={u.active ? undefined : 'dim'}>
        <td>{link ? <Link to={link} state={back}>{name}</Link> : name}</td>
        <td>{u.email}</td>
        <td>{label(u.role)}</td>
        <td>{u.universityNumber ?? '–'}</td>
        <td>{u.active ? t('users.active') : <strong>{t('users.deactivated')}</strong>}</td>
        <td className="actions">
          {mayManage && (
            <ConfirmButton label={u.active ? t('users.deactivate') : t('users.activate')} about={name} danger={u.active} busy={toggle.isPending}
                           question={u.active ? t('users.deactivateQ', { name }) : t('users.activateQ', { name })}
                           confirmLabel={u.active ? t('users.deactivate') : t('users.activate')} onConfirm={() => toggle.mutate(undefined)} />
          )}
          {mayManage && (
            <ConfirmButton label={t('users.issueCode')} about={name} busy={issue.isPending} confirmLabel={t('users.issue')}
                           question={t('users.issueQ', { name })}
                           onConfirm={() => issue.mutate(false)} />
          )}
          {isAdmin && u.id !== me?.id && !changingRole && (
            <button type="button" className="link" aria-label={named(t('users.changeRole'), name)}
                    onClick={() => { setRoleChanged(null); setChangingRole(true) }}>
              {t('users.changeRole')}
            </button>
          )}
          {mayManage && emailOn && (
            <ConfirmButton label={t('users.emailCode')} about={name} busy={issue.isPending} confirmLabel={t('users.issueEmail')}
                           question={t('users.emailCodeQ', { name, email: u.email })}
                           onConfirm={() => issue.mutate(true)} />
          )}
        </td>
      </tr>
      {changingRole && (
        <tr><td colSpan={6}>
          <ChangeRole u={u} onCancel={() => setChangingRole(false)}
                      onDone={(msg) => { setChangingRole(false); setRoleChanged(msg) }} />
        </td></tr>
      )}
      {roleChanged && <tr><td colSpan={6}><p className="ok-text" role="status">{roleChanged}</p></td></tr>}
      {(toggle.isError || issue.isError || issue.isSuccess) && (
        <tr><td colSpan={6}>
          {toggle.isError && <p className="error" role="alert">{toggle.error.message}</p>}
          {issue.isError && <p className="error" role="alert">{issue.error.message}</p>}
          {issue.isSuccess && <p className="ok-text" role="status"><CodeNotice who={name} reply={issue.data as WithCode} /></p>}
        </td></tr>
      )}
    </>
  )
}

/** Texts per role: users.makeAs.<ROLE>, users.nowRole.<ROLE> and users.never.<ROLE>, so each language can decline the role name. */
const ROLES = ['STUDENT', 'TEACHER', 'REGISTRAR', 'ADMIN']

/**
 * Moves an account to another role. Records they already have (as a former student or teacher) are reused, so
 * details are asked only for a role they never had. The server refuses while they still study or teach in a
 * section whose grades are not submitted.
 */
function ChangeRole({ u, onDone, onCancel }: { u: AdminUser; onDone: (msg: string) => void; onCancel: () => void }) {
  const choices = ROLES.filter((r) => r !== u.role)
  const [role, setRole] = useState(choices[0])
  const specs = useSpecializations()
  const depts = useDepartments()
  const change = useWrite((v: Values) => ({ method: 'POST', path: admin(`/users/${u.id}/role`), body: {
    role,
    specializationId: optNum(v.specializationId ?? ''), admissionYear: optNum(v.admissionYear ?? ''),
    universityNumber: opt(v.universityNumber ?? ''), departmentId: optNum(v.departmentId ?? ''),
    academicTitle: opt(v.academicTitle ?? ''), officeNumber: opt(v.officeNumber ?? ''),
  } }))
  const name = `${u.firstName} ${u.lastName}`
  const newRecord = (role === 'STUDENT' && !u.studentId) || (role === 'TEACHER' && !u.teacherId)

  const fields: Field[] = role === 'STUDENT' && !u.studentId ? [
    ...(u.universityNumber ? [] : [{ name: 'universityNumber', label: t('person.uniNumber'), required: true, maxLength: 50 }]),
    { name: 'specializationId', label: t('person.specialization'), type: 'select', required: true,
      options: (specs.data ?? []).map((s) => ({ value: String(s.id), label: `${s.name} (${s.departmentCode})` })) },
    { name: 'admissionYear', label: t('users.admissionYear'), type: 'number', required: true, min: 1950, max: LATEST_ADMISSION_YEAR },
  ] : role === 'TEACHER' && !u.teacherId ? [
    { name: 'departmentId', label: t('field.department'), type: 'select', required: true,
      options: (depts.data ?? []).map((d) => ({ value: String(d.id), label: `${d.name} (${d.code})` })) },
    { name: 'academicTitle', label: t('users.academicTitle'), maxLength: 100 },
    { name: 'officeNumber', label: t('person.office'), maxLength: 50 },
  ] : []

  return (
    <div className="card">
      <label>
        {t('users.changeFrom', { name, role: label(u.role).toLowerCase() })}
        <select value={role} onChange={(e) => { setRole(e.target.value); change.reset() }}>
          {choices.map((r) => <option key={r} value={r}>{label(r)}</option>)}
        </select>
      </label>
      <p className="muted">
        {newRecord ? `${tAny(`users.never.${role}`)} ` : ''}
        {t('users.changeNote')}
      </p>
      <SimpleForm key={role} title={tAny(`users.makeAs.${role}`, { name })} fields={fields}
                  submitLabel={t('users.changeRoleBtn')} busy={change.isPending}
                  error={change.isError ? change.error.message : null}
                  onSubmit={(v) => change.mutate(v, { onSuccess: () => onDone(tAny(`users.nowRole.${role}`, { name })) })}
                  onCancel={onCancel} />
    </div>
  )
}

function CreateUser({ role, onDone, onCancel }: { role: 'STUDENT' | 'TEACHER'; onDone: (msg: ReactNode) => void; onCancel: () => void }) {
  const specs = useSpecializations()
  const depts = useDepartments()
  const emailOn = useEmailCounts().data?.emailEnabled === true
  const create = useWrite((v: Values) => role === 'STUDENT'
    ? { method: 'POST', path: '/api/students/register', body: {
        ...person(v), universityNumber: v.universityNumber.trim(), specializationId: Number(v.specializationId),
        admissionYear: Number(v.admissionYear), ...emailCode(v) } }
    : { method: 'POST', path: '/api/teachers/register', body: {
        ...person(v), departmentId: Number(v.departmentId), specializationId: optNum(v.specializationId),
        academicTitle: opt(v.academicTitle), officeNumber: opt(v.officeNumber), ...emailCode(v) } })
  // Empty ("—") shows the code only; the code is always shown here once.
  const emailField: Field[] = emailOn ? [{ name: 'emailCode', label: t('users.alsoEmail'), type: 'select',
    options: [{ value: 'yes', label: t('users.yesEmail') }] }] : []

  const base: Field[] = [
    { name: 'firstName', label: t('users.firstName'), required: true, maxLength: 50 },
    { name: 'lastName', label: t('users.lastName'), required: true, maxLength: 50 },
    { name: 'email', label: t('login.email'), type: 'email', required: true, maxLength: 150 },
  ]
  const specOptions = (specs.data ?? []).map((s) => ({ value: String(s.id), label: `${s.name} (${s.departmentCode})` }))
  const fields: Field[] = role === 'STUDENT' ? [...base,
    { name: 'universityNumber', label: t('person.uniNumber'), required: true, maxLength: 50 },
    { name: 'specializationId', label: t('person.specialization'), type: 'select', required: true, options: specOptions },
    { name: 'admissionYear', label: t('users.admissionYear'), type: 'number', required: true, min: 1950, max: LATEST_ADMISSION_YEAR },
  ] : [...base,
    { name: 'departmentId', label: t('field.department'), type: 'select', required: true,
      options: (depts.data ?? []).map((d) => ({ value: String(d.id), label: `${d.name} (${d.code})` })) },
    { name: 'specializationId', label: t('person.specialization'), type: 'select', options: specOptions },
    { name: 'academicTitle', label: t('users.academicTitle'), maxLength: 100 },
    { name: 'officeNumber', label: t('person.office'), maxLength: 50 },
  ]
  fields.push(...emailField)

  return (
    <>
      <SimpleForm title={role === 'STUDENT' ? t('users.newStudent') : t('users.newTeacher')} fields={fields} submitLabel={t('users.createAccount')}
                  busy={create.isPending} error={create.isError ? create.error.message : null}
                  onSubmit={(v) => create.mutate(v, {
                    onSuccess: (reply) => onDone(<>{t('users.created')} <CodeNotice who={`${v.firstName.trim()} ${v.lastName.trim()}`} reply={reply as WithCode} /></>),
                  })}
                  onCancel={onCancel} />
    </>
  )
}

const person = (v: Values) => ({
  firstName: v.firstName.trim(), lastName: v.lastName.trim(), email: v.email.trim(),
})

/** Sent only when the admin chose to email the code. */
const emailCode = (v: Values) => (v.emailCode === 'yes' ? { emailCode: true } : {})
