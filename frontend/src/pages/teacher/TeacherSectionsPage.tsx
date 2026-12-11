import { Link } from 'react-router'
import { useTeacherSections } from '../../api/teacherApi'
import { QueryState } from '../../components/QueryState'
import { dayName, label, time } from '../../lib/format'

export function TeacherSectionsPage() {
  const query = useTeacherSections()
  return (
    <section>
      <h1>My sections</h1>
      <QueryState query={query} empty={(d) => d.length === 0} emptyText="You are not assigned to any section yet.">
        {(list) => [...new Set(list.map((s) => s.semester))].map((sem) => (
          <div key={sem}>
            <h2>{sem}</h2>
            <div className="cards">
              {list.filter((s) => s.semester === sem).map((s) => (
                <Link key={s.courseSectionId} to={`/sections/${s.courseSectionId}`}
                      className={`card course-card${s.status === 'CANCELLED' ? ' dim' : ''}`}>
                  <div className="row-between">
                    <strong>{s.courseCode} <span className="muted">section {s.sectionCode}</span></strong>
                    {s.status && <span className={`status status-${s.status.toLowerCase()}`}>{label(s.status)}</span>}
                  </div>
                  <span>{s.courseName}</span>
                  <span className="muted small">
                    {s.activeStudents}{s.capacity != null && ` of ${s.capacity}`} students
                    {s.myRole && <> · {label(s.myRole)} teacher</>}
                  </span>
                  {s.classes.map((c) => (
                    <span key={c.scheduleId} className="small">
                      {dayName(c.dayOfWeek)} {time(c.startTime)}–{time(c.endTime)}, room {c.roomNumber}
                    </span>
                  ))}
                </Link>
              ))}
            </div>
          </div>
        ))}
      </QueryState>
    </section>
  )
}
