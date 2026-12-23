import type { AssessmentSubmissions } from '../../api/teacherTypes'
import { num } from '../../lib/format'
import { classResults } from '../../lib/results'
import { t } from '../../i18n'

/** How the class did: the average in the heading; opened, the other figures and how the scores spread. */
export function ClassResults({ d }: { d: AssessmentSubmissions }) {
  const max = d.assessment.maxPoints
  const r = classResults(d.rows, max)
  if (!r) return null
  const most = Math.max(...r.bands.map((b) => b.count))
  const students = d.rows.filter((x) => x.enrollmentStatus === 'ACTIVE').length
  const figures = [
    [t('results.average'), r.average], [t('results.median'), r.median], [t('results.highest'), r.highest], [t('results.lowest'), r.lowest],
  ] as const
  return (
    <details className="card class-results">
      <summary>{t('results.title', { average: num(r.average), max: num(max) })}</summary>
      <p className="muted small">{t('results.basis', { graded: r.graded, total: students })}</p>
      <dl className="figures">
        {figures.map(([name, value]) => (
          <div key={name}><dt className="muted small">{name}</dt><dd>{num(value)}</dd></div>
        ))}
      </dl>
      <table className="spread">
        <caption>{t('results.spread')}</caption>
        <thead><tr><th scope="col">{t('col.score')}</th><th scope="col">{t('results.students')}</th></tr></thead>
        <tbody>
          {r.bands.map((b) => (
            <tr key={b.from}>
              <th scope="row">{b.from}–{b.to}%</th>
              <td>
                <span className="spread-row">
                  {b.count > 0 && <span className="spread-bar" style={{ width: `${b.count / most * 85}%` }} aria-hidden="true" />}
                  <span>{b.count}</span>
                </span>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </details>
  )
}
