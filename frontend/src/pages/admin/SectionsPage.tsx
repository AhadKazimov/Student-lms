import { useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { admin, optNum, useCourses, useSections, useSemesters, useWrite } from '../../api/adminApi'
import { QueryState } from '../../components/QueryState'
import { SimpleForm } from '../../components/SimpleForm'
import { isoDate, label } from '../../lib/format'
import { useNow } from '../../lib/useNow'
import { currentSemester } from '../../lib/semesters'

export function SectionsPage() {
  const today = isoDate(useNow())
  const [params, setParams] = useSearchParams()
  const semesters = useSemesters()
  const courses = useCourses()
  const fallback = semesters.data ? currentSemester(semesters.data, today)?.id : undefined
  const semesterId = params.get('semester') ? Number(params.get('semester')) || null : fallback ?? null
  const courseId = Number(params.get('course')) || null
  const sections = useSections(semesterId, courseId)
  const [creating, setCreating] = useState(false)
  const create = useWrite((v: Record<string, string>) => ({ method: 'POST', path: admin('/course-sections'), body: {
    courseId: Number(v.courseId), semesterId: Number(v.semesterId), sectionCode: v.sectionCode.trim(), capacity: optNum(v.capacity),
  } }))

  const choose = (k: string, v: string) => {
    const next = new URLSearchParams(params)
    next.set(k, v)
    setParams(next, { replace: true })
  }

  return (
    <section>
      <div className="row-between">
        <h1>Sections</h1>
        {!creating && <button type="button" onClick={() => { create.reset(); setCreating(true) }}>New section</button>}
      </div>
      <div className="filters">
        <label>
          Semester
          <select value={semesterId ?? ''} onChange={(e) => choose('semester', e.target.value || 'all')}>
            <option value="">All semesters</option>
            {(semesters.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </label>
        <label>
          Course
          <select value={courseId ?? ''} onChange={(e) => choose('course', e.target.value)}>
            <option value="">All courses</option>
            {(courses.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.courseCode}</option>)}
          </select>
        </label>
      </div>
      {creating && (
        <SimpleForm title="New section" submitLabel="Create section" busy={create.isPending}
                    error={create.isError ? create.error.message : null}
                    initial={{ semesterId: semesterId ? String(semesterId) : '', courseId: courseId ? String(courseId) : '' }}
                    fields={[
                      { name: 'courseId', label: 'Course', type: 'select', required: true,
                        options: (courses.data ?? []).map((c) => ({ value: String(c.id), label: `${c.courseCode} ${c.courseName}` })) },
                      { name: 'semesterId', label: 'Semester', type: 'select', required: true,
                        options: (semesters.data ?? []).map((s) => ({ value: String(s.id), label: s.name })) },
                      { name: 'sectionCode', label: 'Section code', required: true, maxLength: 10, placeholder: 'A' },
                      { name: 'capacity', label: 'Capacity', type: 'number', min: 1, placeholder: 'No limit' },
                    ]}
                    onSubmit={(v) => create.mutate(v, { onSuccess: () => setCreating(false) })}
                    onCancel={() => setCreating(false)} />
      )}
      <QueryState query={sections} empty={(d) => d.length === 0} emptyText="No sections here.">
        {(list) => (
          <table>
            <thead><tr><th>Section</th><th>Semester</th><th>Students</th><th>Teachers</th><th>Status</th></tr></thead>
            <tbody>
              {list.map((s) => (
                <tr key={s.id} className={s.status === 'CANCELLED' ? 'dim' : undefined}>
                  <td><Link to={`/admin/sections/${s.id}`}><strong>{s.courseCode}</strong> section {s.sectionCode}</Link>
                    <div className="muted small">{s.courseName}</div></td>
                  <td>{s.semester}</td>
                  <td>{s.enrolled}{s.capacity != null && ` of ${s.capacity}`}</td>
                  <td>{s.teachers.length ? s.teachers.map((t) => t.name).join(', ') : <span className="notice small">None</span>}</td>
                  <td>{s.status && <span className={`status status-${s.status.toLowerCase()}`}>{label(s.status)}</span>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </QueryState>
    </section>
  )
}
