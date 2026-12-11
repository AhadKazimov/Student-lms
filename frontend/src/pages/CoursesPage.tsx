import { Link } from 'react-router'
import { useEnrollments } from '../api/queries'
import type { MyEnrollment } from '../api/types'
import { QueryState } from '../components/QueryState'
import { label, num } from '../lib/format'

export function CoursesPage() {
  const query = useEnrollments()
  return (
    <section>
      <div className="row-between">
        <h1>My courses</h1>
        <Link to="/enroll">Find a section to enroll in</Link>
      </div>
      <QueryState query={query} empty={(d) => d.length === 0} emptyText="You are not enrolled in any course yet.">
        {(list) => {
          const semesters = [...new Set(list.map((e) => e.semester))]
          return semesters.map((sem) => (
            <div key={sem}>
              <h2>{sem}</h2>
              <div className="cards">
                {list.filter((e) => e.semester === sem).map((e) => <CourseCard key={e.enrollmentId} e={e} />)}
              </div>
            </div>
          ))
        }}
      </QueryState>
    </section>
  )
}

function CourseCard({ e }: { e: MyEnrollment }) {
  const inactive = e.status !== 'ACTIVE'
  return (
    <Link to={`/courses/${e.courseSectionId}`} className={`card course-card${inactive ? ' dim' : ''}`}>
      <div className="row-between">
        <strong>{e.courseCode}</strong>
        <span className={`status status-${e.status.toLowerCase()}`}>{label(e.status)}</span>
      </div>
      <span>{e.courseName}</span>
      <span className="muted">
        Section {e.sectionCode}{e.credits != null && <> · {e.credits} credits</>}
        {e.teachers.length > 0 && <> · {e.teachers.map((t) => t.name).join(', ')}</>}
      </span>
      {e.finalGrade != null && <span>Final grade: <strong>{num(e.finalGrade)} {e.letterGrade}</strong></span>}
    </Link>
  )
}
