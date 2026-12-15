import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { useSections, useStudent, useStudentTranscript, useTeacherRatings, useTeachers } from '../../api/adminApi'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { label, num } from '../../lib/format'
import { useIsAdmin } from '../../auth/useAuth'

export function AdminStudentPage() {
  const id = Number(useParams().studentId)
  const student = useStudent(id)
  const transcript = useStudentTranscript(id)
  return (
    <section>
      <p><Link to="/admin/users?role=STUDENT">← Users</Link></p>
      <QueryState query={student}>
        {(s) => (
          <>
            <h1>{s.firstName} {s.lastName}</h1>
            <dl className="card facts">
              <dt>Email</dt><dd><a href={`mailto:${s.email}`}>{s.email}</a></dd>
              <dt>University number</dt><dd>{s.universityNumber ?? '–'}</dd>
              <dt>Specialization</dt><dd>{s.specializationName ?? '–'}{s.departmentName && `, ${s.departmentName}`}</dd>
              <dt>Admitted</dt><dd>{s.admissionYear ?? '–'}{s.yearLevel != null && ` · year ${s.yearLevel}`}</dd>
              <dt>Status</dt><dd>{label(s.status)}</dd>
            </dl>
          </>
        )}
      </QueryState>
      <h2>Transcript</h2>
      <QueryState query={transcript}>
        {(t) => (
          <>
            <p>GPA <strong>{num(t.cumulativeGpa)}</strong> · {t.totalCreditsCompleted ?? 0} graded credits</p>
            {t.courses.length === 0 ? <p className="muted">No graded courses yet.</p> : (
              <table>
                <thead><tr><th>Course</th><th>Section</th><th>Credits</th><th>Grade</th><th>Letter</th></tr></thead>
                <tbody>
                  {t.courses.map((c) => (
                    <tr key={`${c.courseCode}-${c.sectionCode}`}>
                      <td><strong>{c.courseCode}</strong> {c.courseName}</td><td>{c.sectionCode}</td>
                      <td>{c.credits ?? '–'}</td><td>{num(c.finalGrade)}</td><td><strong>{c.letterGrade ?? '–'}</strong></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </>
        )}
      </QueryState>
    </section>
  )
}

export function AdminTeacherPage() {
  const id = Number(useParams().teacherId)
  const teachers = useTeachers()
  const [page, setPage] = useState(0)
  const sections = useSections({ teacherId: id, page })
  const isAdmin = useIsAdmin()
  const ratings = useTeacherRatings(id, isAdmin)
  const t = teachers.data?.find((x) => x.teacherId === id)
  const average = ratings.data?.length ? ratings.data.reduce((a, r) => a + r.rating, 0) / ratings.data.length : null

  return (
    <section>
      <p><Link to="/admin/users?role=TEACHER">← Users</Link></p>
      <QueryState query={teachers}>
        {() => !t ? <p className="error" role="alert">Teacher not found.</p> : (
          <>
            <h1>{t.academicTitle && `${t.academicTitle} `}{t.firstName} {t.lastName}</h1>
            <dl className="card facts">
              <dt>Email</dt><dd><a href={`mailto:${t.email}`}>{t.email}</a></dd>
              <dt>Department</dt><dd>{t.departmentName ?? '–'}</dd>
              <dt>Specialization</dt><dd>{t.specializationName ?? '–'}</dd>
              <dt>Office</dt><dd>{t.officeNumber ?? '–'}</dd>
            </dl>
          </>
        )}
      </QueryState>
      <h2>Sections</h2>
      <QueryState query={sections} empty={(d) => d.total === 0} emptyText="Not assigned to any section.">
        {({ items: taught, total, size }) => (
          <>
            <ul className="list">
              {taught.map((s) => (
                <li key={s.id}><Link to={`/admin/sections/${s.id}`}>{s.courseCode} section {s.sectionCode}</Link> <span className="muted">{s.semester}</span></li>
              ))}
            </ul>
            <Pager page={page} size={size} total={total} shown={taught.length} onPage={setPage} />
          </>
        )}
      </QueryState>
      {isAdmin && <h2>Ratings</h2>}
      {isAdmin && <QueryState query={ratings} empty={(d) => d.length === 0} emptyText="No ratings yet.">
        {(list) => (
          <>
            <p>Average <strong>{num(average)} / 5</strong> from {list.length}</p>
            <ul className="list">
              {list.map((r) => (
                <li key={r.feedbackId}>
                  <span className="rating-stars" aria-label={`${r.rating} of 5`}>{'★'.repeat(r.rating)}{'☆'.repeat(5 - r.rating)}</span>{' '}
                  {r.comment ?? <span className="muted">No comment</span>}{r.sectionCode && <span className="muted small"> · section {r.sectionCode}</span>}
                </li>
              ))}
            </ul>
          </>
        )}
      </QueryState>}
    </section>
  )
}
