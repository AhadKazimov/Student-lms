import { useTranscript } from '../api/queries'
import { QueryState } from '../components/QueryState'
import { num } from '../lib/format'

export function TranscriptPage() {
  const query = useTranscript()
  return (
    <section>
      <h1>Transcript</h1>
      <QueryState query={query}>
        {(t) => (
          <>
            <div className="stats">
              <div className="card stat"><span className="muted">Cumulative GPA</span><span className="big">{num(t.cumulativeGpa)}</span></div>
              <div className="card stat"><span className="muted">Graded credits</span><span className="big">{t.totalCreditsCompleted ?? 0}</span><span className="muted small">all graded courses, failed ones too</span></div>
            </div>
            {t.courses.length === 0 ? <p className="muted">No graded courses yet.</p> : (
              <table>
                <thead><tr><th>Course</th><th>Section</th><th>Credits</th><th>Grade</th><th>Letter</th></tr></thead>
                <tbody>
                  {t.courses.map((c) => (
                    <tr key={`${c.courseCode}-${c.sectionCode}`}>
                      <td><strong>{c.courseCode}</strong> {c.courseName}</td>
                      <td>{c.sectionCode}</td>
                      <td>{c.credits ?? '–'}</td>
                      <td>{num(c.finalGrade)}</td>
                      <td><strong>{c.letterGrade ?? '–'}</strong></td>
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
