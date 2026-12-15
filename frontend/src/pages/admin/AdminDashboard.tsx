import { Link } from 'react-router'
import { useAdminExams, useDashboard, useSemesters } from '../../api/adminApi'
import { useIsAdmin } from '../../auth/useAuth'
import { QueryState } from '../../components/QueryState'
import { isoDate, label } from '../../lib/format'
import { currentSemester } from '../../lib/semesters'
import { useNow } from '../../lib/useNow'

export function AdminDashboard() {
  const today = isoDate(useNow())
  const semesters = useSemesters()
  const current = semesters.data ? currentSemester(semesters.data, today) : undefined
  // Counted on the server: the lists may be far too long to load here.
  const dash = useDashboard(current?.id ?? null, semesters.isSuccess)
  const isAdmin = useIsAdmin()
  const exams = useAdminExams(isAdmin)
  const d = dash.data
  const pending = (exams.data ?? []).filter((e) => e.status === 'PENDING')
  const more = (shown: number, all: number) => all > shown && (
    <li className="muted small">and {all - shown} more · <Link to="/admin/sections">all sections</Link></li>
  )

  return (
    <section>
      <h1>Dashboard</h1>
      <div className="stats">
        <div className="card stat"><span className="muted">Students</span><span className="big">{d ? d.activeStudents.toLocaleString() : '…'}</span></div>
        <div className="card stat"><span className="muted">Teachers</span><span className="big">{d ? d.activeTeachers.toLocaleString() : '…'}</span></div>
        <div className="card stat">
          <span className="muted">Sections{current && ` in ${current.name}`}</span>
          <span className="big">{d ? d.sections.toLocaleString() : '…'}</span>
        </div>
      </div>
      <div className="grid-2">
        {isAdmin && (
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
        )}
        <div className="card">
          <h2>Sections without a teacher</h2>
          <QueryState query={dash} empty={(x) => x.withoutTeacherCount === 0} emptyText="Every section has a teacher.">
            {(x) => (
              <ul className="list">
                {x.withoutTeacher.map((s) => <li key={s.id}><Link to={`/admin/sections/${s.id}`}>{s.courseCode} section {s.sectionCode}</Link></li>)}
                {more(x.withoutTeacher.length, x.withoutTeacherCount)}
              </ul>
            )}
          </QueryState>
        </div>
        <div className="card">
          <h2>Full or nearly full</h2>
          <QueryState query={dash} empty={(x) => x.nearlyFullCount === 0} emptyText="No section is above 90% of its capacity.">
            {(x) => (
              <ul className="list">
                {x.nearlyFull.map((s) => (
                  <li key={s.id}>
                    <Link to={`/admin/sections/${s.id}`}>{s.courseCode} section {s.sectionCode}</Link>{' '}
                    <span className="muted">{s.enrolled} of {s.capacity}</span>
                  </li>
                ))}
                {more(x.nearlyFull.length, x.nearlyFullCount)}
              </ul>
            )}
          </QueryState>
        </div>
      </div>
    </section>
  )
}
