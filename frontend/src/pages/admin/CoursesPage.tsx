import { useState } from 'react'
import { admin, opt, optNum, useCourses, useDepartments, useWrite } from '../../api/adminApi'
import type { Course } from '../../api/adminTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SimpleForm, type Values } from '../../components/SimpleForm'

export function CoursesPage() {
  const courses = useCourses()
  const depts = useDepartments()
  const [editing, setEditing] = useState<Course | 'new' | null>(null)
  const save = useWrite((v: Values) => {
    const body = { departmentId: Number(v.departmentId), courseCode: v.courseCode.trim(), courseName: v.courseName.trim(),
                   description: opt(v.description), credits: optNum(v.credits) }
    return editing && editing !== 'new'
      ? { method: 'PUT', path: admin(`/courses/${editing.id}`), body }
      : { method: 'POST', path: admin('/courses'), body }
  })
  const remove = useWrite((id: number) => ({ method: 'DELETE', path: admin(`/courses/${id}`) }))

  const start = (c: Course | 'new') => { save.reset(); setEditing(c) }
  const initial = editing && editing !== 'new' ? {
    departmentId: String(editing.departmentId), courseCode: editing.courseCode, courseName: editing.courseName,
    description: editing.description ?? '', credits: editing.credits == null ? '' : String(editing.credits),
  } : undefined

  return (
    <section>
      <div className="row-between">
        <h1>Courses</h1>
        {editing === null && <button type="button" onClick={() => start('new')}>New course</button>}
      </div>
      {editing !== null && (
        <SimpleForm key={editing === 'new' ? 'new' : editing.id} title={editing === 'new' ? 'New course' : `Edit ${editing.courseCode}`}
                    initial={initial} submitLabel={editing === 'new' ? 'Create course' : 'Save changes'}
                    busy={save.isPending} error={save.isError ? save.error.message : null}
                    fields={[
                      { name: 'courseCode', label: 'Code', required: true, maxLength: 20 },
                      { name: 'departmentId', label: 'Department', type: 'select', required: true,
                        options: (depts.data ?? []).map((d) => ({ value: String(d.id), label: `${d.name} (${d.code})` })) },
                      { name: 'courseName', label: 'Name', required: true, wide: true, maxLength: 150 },
                      { name: 'credits', label: 'Credits', type: 'number', min: 0 },
                      { name: 'description', label: 'Description', type: 'textarea' },
                    ]}
                    check={(v) => v.credits !== '' && !(Number(v.credits) >= 0 && Number(v.credits) <= 30) ? 'Credits must be 0 to 30.' : null}
                    onSubmit={(v) => save.mutate(v, { onSuccess: () => setEditing(null) })}
                    onCancel={() => setEditing(null)} />
      )}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={courses} empty={(d) => d.length === 0} emptyText="No courses yet.">
        {(list) => (
          <table>
            <thead><tr><th>Code</th><th>Name</th><th>Department</th><th>Credits</th><th /></tr></thead>
            <tbody>
              {list.map((c) => (
                <tr key={c.id}>
                  <td><strong>{c.courseCode}</strong></td>
                  <td>{c.courseName}{c.description && <div className="muted small">{c.description}</div>}</td>
                  <td>{c.departmentCode}</td>
                  <td>{c.credits ?? '–'}</td>
                  <td className="actions">
                    <button type="button" className="link" onClick={() => start(c)}>Edit</button>
                    <ConfirmButton label="Delete" danger question={`Delete ${c.courseCode}?`} confirmLabel="Delete"
                                   busy={remove.isPending} onConfirm={() => remove.mutate(c.id)} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </QueryState>
    </section>
  )
}
