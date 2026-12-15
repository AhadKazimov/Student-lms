import { useDeferredValue, useState, type ReactNode } from 'react'
import { Link, useSearchParams } from 'react-router'
import { admin, opt, optNum, useDepartments, useSpecializations, useUsers, useWrite } from '../../api/adminApi'
import type { AdminUser } from '../../api/adminTypes'
import { useEmailCounts } from '../../api/emailApi'
import { useAuth, useIsAdmin } from '../../auth/useAuth'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SimpleForm, type Field, type Values } from '../../components/SimpleForm'
import { Pager } from '../../components/Pager'
import { dateTime, label } from '../../lib/format'
import { usePage } from '../../lib/usePage'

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
      One-time login code for {who}: <strong className="code">{code}</strong>
      {until && <> (works once, until {dateTime(until)})</>}. Give it to them now: it is not shown again. They log in
      with it as their password and then choose their own.
      {(reply.emailed || reply.codeEmailed) && <> It is also being emailed to them.</>}
    </span>
  )
}

export function UsersPage() {
  const [params] = useSearchParams()
  const [role, setRole] = useState(params.get('role') ?? '')
  const [search, setSearch] = useState('')
  const q = useDeferredValue(search.trim())
  const [page, setPage] = usePage()
  const users = useUsers(role, q, page)
  const restart = () => { if (page !== 0) setPage(0) }
  const [creating, setCreating] = useState<'STUDENT' | 'TEACHER' | null>(null)
  const [done, setDone] = useState<ReactNode | null>(null)

  return (
    <section>
      <h1>Users</h1>
      <div className="row-between">
        <div className="filters">
          <label>
            Role
            <select value={role} onChange={(e) => { setRole(e.target.value); restart() }}>
              <option value="">Everyone</option>
              <option value="STUDENT">Students</option>
              <option value="TEACHER">Teachers</option>
              <option value="REGISTRAR">Registrars</option>
              <option value="ADMIN">Admins</option>
            </select>
          </label>
          <label>
            Search
            <input type="search" placeholder="Name, email or number" value={search} onChange={(e) => { setSearch(e.target.value); restart() }} />
          </label>
        </div>
        {creating === null && (
          <div className="row">
            <button type="button" onClick={() => { setDone(null); setCreating('STUDENT') }}>New student</button>
            <button type="button" onClick={() => { setDone(null); setCreating('TEACHER') }}>New teacher</button>
          </div>
        )}
      </div>
      {creating && (
        <CreateUser role={creating} onDone={(msg) => { setCreating(null); setDone(msg) }} onCancel={() => setCreating(null)} />
      )}
      {done && <p className="ok-text" role="status">{done}</p>}
      <QueryState query={users} empty={(d) => d.total === 0} emptyText="Nobody matches.">
        {({ items: list, total, size }) => (
          <>
          <table>
            <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Number</th><th>Account</th><th /></tr></thead>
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
        <td>{link ? <Link to={link}>{name}</Link> : name}</td>
        <td>{u.email}</td>
        <td>{label(u.role)}</td>
        <td>{u.universityNumber ?? '–'}</td>
        <td>{u.active ? 'Active' : <strong>Deactivated</strong>}</td>
        <td className="actions">
          {mayManage && (
            <ConfirmButton label={u.active ? 'Deactivate' : 'Activate'} danger={u.active} busy={toggle.isPending}
                           question={u.active ? `Deactivate ${name}? They can no longer log in.` : `Let ${name} log in again?`}
                           confirmLabel={u.active ? 'Deactivate' : 'Activate'} onConfirm={() => toggle.mutate(undefined)} />
          )}
          {mayManage && (
            <ConfirmButton label="Issue login code" busy={issue.isPending} confirmLabel="Issue code"
                           question={`Give ${name} a one-time login code? Their current password stops working and they are logged out everywhere.`}
                           onConfirm={() => issue.mutate(false)} />
          )}
          {isAdmin && u.id !== me?.id && !changingRole && (
            <button type="button" className="link" onClick={() => { setRoleChanged(null); setChangingRole(true) }}>
              Change role…
            </button>
          )}
          {mayManage && emailOn && (
            <ConfirmButton label="Email login code" busy={issue.isPending} confirmLabel="Issue and email"
                           question={`Email ${name} a one-time login code at ${u.email}? Their current password stops working and they are logged out everywhere.`}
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

const ROLES = [
  { value: 'STUDENT', label: 'Student' },
  { value: 'TEACHER', label: 'Teacher' },
  { value: 'REGISTRAR', label: 'Registrar' },
  { value: 'ADMIN', label: 'Admin' },
]

/**
 * Moves an account to another role. Records they already have (as a former student or teacher) are reused, so
 * details are asked only for a role they never had. The server refuses while they still study or teach in a
 * section whose grades are not submitted.
 */
function ChangeRole({ u, onDone, onCancel }: { u: AdminUser; onDone: (msg: string) => void; onCancel: () => void }) {
  const choices = ROLES.filter((r) => r.value !== u.role)
  const [role, setRole] = useState(choices[0].value)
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
    ...(u.universityNumber ? [] : [{ name: 'universityNumber', label: 'University number', required: true, maxLength: 50 }]),
    { name: 'specializationId', label: 'Specialization', type: 'select', required: true,
      options: (specs.data ?? []).map((s) => ({ value: String(s.id), label: `${s.name} (${s.departmentCode})` })) },
    { name: 'admissionYear', label: 'Admission year', type: 'number', required: true, min: 1950, max: LATEST_ADMISSION_YEAR },
  ] : role === 'TEACHER' && !u.teacherId ? [
    { name: 'departmentId', label: 'Department', type: 'select', required: true,
      options: (depts.data ?? []).map((d) => ({ value: String(d.id), label: `${d.name} (${d.code})` })) },
    { name: 'academicTitle', label: 'Academic title', maxLength: 100 },
    { name: 'officeNumber', label: 'Office', maxLength: 50 },
  ] : []
  const roleName = (ROLES.find((r) => r.value === role)?.label ?? role).toLowerCase()

  return (
    <div className="card">
      <label>
        Change {name} from {label(u.role).toLowerCase()} to
        <select value={role} onChange={(e) => { setRole(e.target.value); change.reset() }}>
          {choices.map((r) => <option key={r.value} value={r.value}>{r.label}</option>)}
        </select>
      </label>
      <p className="muted">
        {newRecord ? `They have never been a ${roleName}, so their ${roleName} details are needed. ` : ''}
        Their grades, sections and history stay as they are. They are logged out everywhere and see the {roleName} menu
        at their next login. This is refused while they still study or teach in a section whose grades are not
        submitted.
      </p>
      <SimpleForm key={role} title={`Make ${name} ${role === 'ADMIN' ? 'an' : 'a'} ${roleName}`} fields={fields}
                  submitLabel="Change role" busy={change.isPending}
                  error={change.isError ? change.error.message : null}
                  onSubmit={(v) => change.mutate(v, { onSuccess: () => onDone(`${name} is now ${role === 'ADMIN' ? 'an' : 'a'} ${roleName}.`) })}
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
  const emailField: Field[] = emailOn ? [{ name: 'emailCode', label: 'Also email the login code to them?', type: 'select',
    options: [{ value: 'yes', label: 'Yes, email it' }] }] : []

  const base: Field[] = [
    { name: 'firstName', label: 'First name', required: true, maxLength: 50 },
    { name: 'lastName', label: 'Last name', required: true, maxLength: 50 },
    { name: 'email', label: 'Email', type: 'email', required: true, maxLength: 150 },
  ]
  const specOptions = (specs.data ?? []).map((s) => ({ value: String(s.id), label: `${s.name} (${s.departmentCode})` }))
  const fields: Field[] = role === 'STUDENT' ? [...base,
    { name: 'universityNumber', label: 'University number', required: true, maxLength: 50 },
    { name: 'specializationId', label: 'Specialization', type: 'select', required: true, options: specOptions },
    { name: 'admissionYear', label: 'Admission year', type: 'number', required: true, min: 1950, max: LATEST_ADMISSION_YEAR },
  ] : [...base,
    { name: 'departmentId', label: 'Department', type: 'select', required: true,
      options: (depts.data ?? []).map((d) => ({ value: String(d.id), label: `${d.name} (${d.code})` })) },
    { name: 'specializationId', label: 'Specialization', type: 'select', options: specOptions },
    { name: 'academicTitle', label: 'Academic title', maxLength: 100 },
    { name: 'officeNumber', label: 'Office', maxLength: 50 },
  ]
  fields.push(...emailField)

  return (
    <>
      <SimpleForm title={role === 'STUDENT' ? 'New student' : 'New teacher'} fields={fields} submitLabel="Create account"
                  busy={create.isPending} error={create.isError ? create.error.message : null}
                  onSubmit={(v) => create.mutate(v, {
                    onSuccess: (reply) => onDone(<>Account created. <CodeNotice who={`${v.firstName.trim()} ${v.lastName.trim()}`} reply={reply as WithCode} /></>),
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
