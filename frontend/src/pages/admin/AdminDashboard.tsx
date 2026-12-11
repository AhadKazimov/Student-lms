import { Link } from 'react-router'
import { useAdminExams, useSections, useSemesters, useUsers } from '../../api/adminApi'
import { QueryState } from '../../components/QueryState'
import { isoDate, label } from '../../lib/format'
import { currentSemester } from '../../lib/semesters'
import { useNow } from '../../lib/useNow'

export function AdminDashboard() {
  const today = isoDate(useNow())
  const semesters = useSemesters()
  const current = semesters.data ? currentSemester(semesters.data, today) : undefined
  const sections = useSections(current?.id ?? null)
  const exams = useAdminExams()
  const users = useUsers('', '')

  const live = (sections.data ?? []).filter((s) => s.status !== 'CANCELLED')
  const noTeacher = live.filter((s) => s.teachers.length === 0)
  const full = live.filter((s) => s.capacity != null && s.enrolled >= s.capacity * 0.9)
  const pending = (exams.data ?? []).filter((e) => e.status === 'PENDING')
  const count = (role: string) => (users.data ?? []).filter((u) => u.role === role && u.active).length

  return (
    <section>
      <h1>Dashboard</h1>
      <div className="stats">
        <div className="card stat"><span className="muted">Students</span><span className="big">{users.data ? count('STUDENT') : '…'}</span></div>
        <div className="card stat"><span className="muted">Teachers</span><span className="big">{users.data ? count('TEACHER') : '…'}</span></div>
        <div className="card stat">
          <span className="muted">Sections{current && ` in ${current.name}`}</span>
          <span className="big">{sections.data ? live.length : '…'}</span>
        </div>
      </div>
      <div className="grid-2">
        <div className="card">
          <h2>Exam papers to review</h2>
          <QueryState query={exams} empty={() => pending.length === 0} emptyText="Nothing waiting.">
            {() => (
              <ul className="list">
                {pending.map((e) => <li key={e.examId}>{e.courseCode}: {label(e.examType)}</li>)}
                <li><Link to="/admin/exams">Review them</Link></li>
              </ul>
            )}
          </QueryState>
        </div>
        <div className="card">
          <h2>Sections without a teacher</h2>
          <QueryState query={sections} empty={() => noTeacher.length === 0} emptyText="Every section has a teacher.">
            {() => (
              <ul className="list">
                {noTeacher.map((s) => <li key={s.id}><Link to={`/admin/sections/${s.id}`}>{s.courseCode} section {s.sectionCode}</Link></li>)}
              </ul>
            )}
          </QueryState>
        </div>
        <div className="card">
          <h2>Full or nearly full</h2>
          <QueryState query={sections} empty={() => full.length === 0} emptyText="No section is above 90% of its capacity.">
            {() => (
              <ul className="list">
                {full.map((s) => (
                  <li key={s.id}>
                    <Link to={`/admin/sections/${s.id}`}>{s.courseCode} section {s.sectionCode}</Link>{' '}
                    <span className="muted">{s.enrolled} of {s.capacity}</span>
                  </li>
                ))}
              </ul>
            )}
          </QueryState>
        </div>
      </div>
    </section>
  )
}
