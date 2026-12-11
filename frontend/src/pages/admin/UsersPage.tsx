import { useDeferredValue, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { admin, opt, optNum, useDepartments, useSpecializations, useUsers, useWrite } from '../../api/adminApi'
import type { AdminUser } from '../../api/adminTypes'
import { useAuth } from '../../auth/useAuth'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SimpleForm, type Field, type Values } from '../../components/SimpleForm'
import { label } from '../../lib/format'

const PASSWORD_RULE = (p: string) => p !== '' && (p.length < 8 || p.length > 72) ? 'The password must be 8 to 72 characters.' : null

export function UsersPage() {
  const [params] = useSearchParams()
  const [role, setRole] = useState(params.get('role') ?? '')
  const [search, setSearch] = useState('')
  const q = useDeferredValue(search.trim())
  const users = useUsers(role, q)
  const [creating, setCreating] = useState<'STUDENT' | 'TEACHER' | null>(null)
  const [done, setDone] = useState<string | null>(null)

  return (
    <section>
      <h1>Users</h1>
      <div className="row-between">
        <div className="filters">
          <label>
            Role
            <select value={role} onChange={(e) => setRole(e.target.value)}>
              <option value="">Everyone</option>
              <option value="STUDENT">Students</option>
              <option value="TEACHER">Teachers</option>
              <option value="ADMIN">Admins</option>
            </select>
          </label>
          <label>
            Search
            <input type="search" placeholder="Name, email or number" value={search} onChange={(e) => setSearch(e.target.value)} />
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
      <QueryState query={users} empty={(d) => d.length === 0} emptyText="Nobody matches.">
        {(list) => (
          <table>
            <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Number</th><th>Account</th><th /></tr></thead>
            <tbody>{list.map((u) => <UserRow key={u.id} u={u} />)}</tbody>
          </table>
        )}
      </QueryState>
    </section>
  )
}

function UserRow({ u }: { u: AdminUser }) {
  const { user: me } = useAuth()
  const [resetting, setResetting] = useState(false)
  const toggle = useWrite(() => ({ method: 'POST', path: admin(`/users/${u.id}/${u.active ? 'deactivate' : 'activate'}`) }))
  const reset = useWrite((p: string) => ({ method: 'POST', path: admin(`/users/${u.id}/reset-password`), body: { newPassword: p } }))
  const name = `${u.firstName} ${u.lastName}`
  const link = u.studentId ? `/admin/students/${u.studentId}` : u.teacherId ? `/admin/teachers/${u.teacherId}` : null

  return (
    <>
      <tr className={u.active ? undefined : 'dim'}>
        <td>{link ? <Link to={link}>{name}</Link> : name}</td>
        <td>{u.email}</td>
        <td>{label(u.role)}</td>
        <td>{u.universityNumber ?? '–'}</td>
        <td>{u.active ? 'Active' : <strong>Deactivated</strong>}</td>
        <td className="actions">
          {u.id !== me?.id && (
            <ConfirmButton label={u.active ? 'Deactivate' : 'Activate'} danger={u.active} busy={toggle.isPending}
                           question={u.active ? `Deactivate ${name}? They can no longer log in.` : `Let ${name} log in again?`}
                           confirmLabel={u.active ? 'Deactivate' : 'Activate'} onConfirm={() => toggle.mutate(undefined)} />
          )}
          <button type="button" className="link" onClick={() => { reset.reset(); setResetting(!resetting) }}>Reset password</button>
        </td>
      </tr>
      {(toggle.isError || resetting || reset.isSuccess) && (
        <tr><td colSpan={6}>
          {toggle.isError && <p className="error" role="alert">{toggle.error.message}</p>}
          {reset.isSuccess && !resetting && <p className="ok-text" role="status">New password set for {name}. Give it to them; it is not shown again.</p>}
          {resetting && (
            <SimpleForm title={`New password for ${name}`} submitLabel="Set password" busy={reset.isPending}
                        error={reset.isError ? reset.error.message : null}
                        fields={[{ name: 'p', label: 'New password', type: 'password', required: true, maxLength: 72 }]}
                        check={(v) => PASSWORD_RULE(v.p)}
                        onSubmit={(v) => reset.mutate(v.p, { onSuccess: () => setResetting(false) })}
                        onCancel={() => setResetting(false)} />
          )}
        </td></tr>
      )}
    </>
  )
}

function CreateUser({ role, onDone, onCancel }: { role: 'STUDENT' | 'TEACHER'; onDone: (msg: string) => void; onCancel: () => void }) {
  const specs = useSpecializations()
  const depts = useDepartments()
  const create = useWrite((v: Values) => role === 'STUDENT'
    ? { method: 'POST', path: '/api/students/register', body: {
        ...person(v), universityNumber: v.universityNumber.trim(), specializationId: Number(v.specializationId),
        admissionYear: optNum(v.admissionYear) } }
    : { method: 'POST', path: '/api/teachers/register', body: {
        ...person(v), departmentId: Number(v.departmentId), specializationId: optNum(v.specializationId),
        academicTitle: opt(v.academicTitle), officeNumber: opt(v.officeNumber) } })

  const base: Field[] = [
    { name: 'firstName', label: 'First name', required: true, maxLength: 50 },
    { name: 'lastName', label: 'Last name', required: true, maxLength: 50 },
    { name: 'email', label: 'Email', type: 'email', required: true, maxLength: 150 },
    { name: 'password', label: 'Starting password', type: 'password', required: true, maxLength: 72 },
  ]
  const specOptions = (specs.data ?? []).map((s) => ({ value: String(s.id), label: `${s.name} (${s.departmentCode})` }))
  const fields: Field[] = role === 'STUDENT' ? [...base,
    { name: 'universityNumber', label: 'University number', required: true, maxLength: 50 },
    { name: 'specializationId', label: 'Specialization', type: 'select', required: true, options: specOptions },
    { name: 'admissionYear', label: 'Admission year', type: 'number', min: 1900 },
  ] : [...base,
    { name: 'departmentId', label: 'Department', type: 'select', required: true,
      options: (depts.data ?? []).map((d) => ({ value: String(d.id), label: `${d.name} (${d.code})` })) },
    { name: 'specializationId', label: 'Specialization', type: 'select', options: specOptions },
    { name: 'academicTitle', label: 'Academic title', maxLength: 100 },
    { name: 'officeNumber', label: 'Office', maxLength: 50 },
  ]

  return (
    <>
      <SimpleForm title={role === 'STUDENT' ? 'New student' : 'New teacher'} fields={fields} submitLabel="Create account"
                  busy={create.isPending} error={create.isError ? create.error.message : null}
                  check={(v) => PASSWORD_RULE(v.password)}
                  onSubmit={(v) => create.mutate(v, {
                    onSuccess: () => onDone(`Account created for ${v.firstName.trim()} ${v.lastName.trim()}. Give them the starting password; they can change it under Account.`),
                  })}
                  onCancel={onCancel} />
    </>
  )
}

const person = (v: Values) => ({
  firstName: v.firstName.trim(), lastName: v.lastName.trim(), email: v.email.trim(), password: v.password,
})
