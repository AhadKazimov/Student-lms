import { GraduationCap } from 'lucide-react'
import { Link } from 'react-router'
import { useTranscript } from '../api/queries'
import { QueryState } from '../components/QueryState'
import { num } from '../lib/format'
import { t } from '../i18n'

export function TranscriptPage() {
  const query = useTranscript()
  return (
    <section>
      <h1>{t('menu.transcript')}</h1>
      <QueryState query={query}>
        {(tr) => (
          <>
            <div className="stats">
              <div className="card stat"><span className="muted">{t('transcript.gpa')}</span><span className="big">{tr.totalCreditsCompleted ? num(tr.cumulativeGpa) : '–'}</span>{!tr.totalCreditsCompleted && <span className="muted small">{t('transcript.noGpaYet')}</span>}</div>
              <div className="card stat"><span className="muted">{t('transcript.credits')}</span><span className="big">{tr.totalCreditsCompleted ?? 0}</span><span className="muted small">{t('transcript.creditsNote')}</span></div>
            </div>
            {tr.courses.length === 0 ? <div className="empty"><GraduationCap size={26} aria-hidden="true" /><p>{t('transcript.empty')}</p></div> : (
              <>
              <p><Link to="/transcript/print">{t('tprint.open')}</Link></p>
              <table className="wide" aria-label={t('menu.transcript')}>
                <thead><tr><th>{t('col.course')}</th><th>{t('col.section')}</th><th>{t('field.semester')}</th><th>{t('col.credits')}</th><th>{t('col.grade')}</th><th>{t('col.letter')}</th></tr></thead>
                <tbody>
                  {tr.courses.map((c) => (
                    <tr key={`${c.courseCode}-${c.sectionCode}-${c.semester}`}>
                      <td><strong>{c.courseCode}</strong> {c.courseName}{c.gradeBeforeRetake != null && <div className="muted small">{t('retake.onTranscript', { grade: num(c.gradeBeforeRetake), letter: c.letterBeforeRetake ?? '' })}</div>}{!c.counted && <div className="muted small">{t('transcript.notCounted')}</div>}</td>
                      <td>{c.sectionCode}</td>
                      <td>{c.semester ?? '–'}</td>
                      <td>{c.credits ?? '–'}</td>
                      <td>{num(c.finalGrade)}</td>
                      <td><strong>{c.letterGrade ?? '–'}</strong></td>
                    </tr>
                  ))}
                </tbody>
              </table>
              </>
            )}
          </>
        )}
      </QueryState>
    </section>
  )
}
