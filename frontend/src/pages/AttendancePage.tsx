import { useAttendance } from '../api/queries'
import { QueryState } from '../components/QueryState'
import { date, dayName, label, num, time } from '../lib/format'

export function AttendancePage() {
  const query = useAttendance()
  return (
    <section>
      <h1>Attendance</h1>
      <p className="muted">Rate = (present + late) ÷ marked classes. Excused classes count as not attended.</p>
      <QueryState query={query} empty={(d) => d.length === 0} emptyText="You have no active courses.">
        {(sections) => (
          <div className="stack">
            {sections.map((s) => (
              <div key={s.courseSectionId} className="card">
                <div className="row-between">
                  <h2>{s.courseCode} <span className="muted">section {s.sectionCode}</span></h2>
                  <span className="big">{s.attendanceRate === null ? '–' : `${num(s.attendanceRate)}%`}</span>
                </div>
                <p className="muted">{s.courseName}</p>
                <p className="chips">
                  <span className="chip ok">{s.present} present</span>
                  <span className="chip warn">{s.late} late</span>
                  <span className="chip">{s.excused} excused</span>
                  <span className="chip bad">{s.absent} absent</span>
                </p>
                {s.total === 0 ? <p className="muted">No classes marked yet.</p> : (
                  <details>
                    <summary>All {s.total} marked classes</summary>
                    <table>
                      <thead><tr><th>Date</th><th>Class</th><th>Status</th><th>Note</th></tr></thead>
                      <tbody>
                        {s.records.map((r, i) => (
                          <tr key={i}>
                            <td>{date(r.date)}</td>
                            <td>{dayName(r.dayOfWeek)} {time(r.startTime)}–{time(r.endTime)}</td>
                            <td><span className={`status status-${r.status.toLowerCase()}`}>{label(r.status)}</span></td>
                            <td>{r.note}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </details>
                )}
              </div>
            ))}
          </div>
        )}
      </QueryState>
    </section>
  )
}
